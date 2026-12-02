package com.academic.platform.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

class GenerationJobsTest {
    private final ObjectMapper json = new ObjectMapper();
    private final ModelGateway model = mock(ModelGateway.class);
    private final jakarta.validation.ValidatorFactory validation = Validation.buildDefaultValidatorFactory();
    private JdbcTemplate db;
    private GenerationJobs jobs;

    @BeforeEach void setup() {
        var datasource = new DriverManagerDataSource("jdbc:h2:mem:generation_jobs;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        db = new JdbcTemplate(datasource);
        db.execute("DROP ALL OBJECTS");
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V12__generation_jobs.sql")).execute(datasource);
        var manager = new DataSourceTransactionManager(datasource);
        var materials = new ProjectMaterials(db, new TransactionTemplate(manager),json);
        jobs = new GenerationJobs(db,json,validation.getValidator(),new GenerationActions(model),new ThesisSuggestions(db,materials,model),manager);
    }

    @AfterEach void close() { validation.close(); }

    @Test void sameUuidReplaysOnceAndRemainsOwnerScoped() {
        UUID id = UUID.randomUUID();
        JsonNode input = polish("Review the scope");
        assertEquals("QUEUED",jobs.submit("12","polish",id,null,input).status());
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM generated_content_jobs WHERE input_json IS NULL",Integer.class));
        verifyNoInteractions(model);
        assertEquals(id.toString(),jobs.latest("12","polish",null).orElseThrow().id());
        assertTrue(jobs.latest("13","polish",null).isEmpty());
        assertStatus(404, () -> jobs.get("13",id));
        assertStatus(404, () -> jobs.retry("13",id));
        assertStatus(409, () -> jobs.submit("12","polish",id,null,polish("Changed scope")));
        when(model.generate(anyString(),anyString(),anyString(),anyInt())).thenReturn("An editable passage.");
        jobs.run(id.toString());
        jobs.run(id.toString());
        var result = jobs.submit("12","polish",id,null,input);
        assertEquals("SUCCEEDED",result.status());
        assertEquals("An editable passage.",result.result().path("text").textValue());
        assertEquals("EN",result.result().path("language").textValue());
        assertNull(db.queryForObject("SELECT input_json FROM generated_content_jobs WHERE id=?",String.class,id.toString()));
        verify(model,times(1)).generate(anyString(),anyString(),anyString(),anyInt());
    }

    @Test void concurrentlySubmittedJobsRejectMoreThanTwoAndSameContext() throws Exception {
        try (var tasks = Executors.newFixedThreadPool(5)) {
            CountDownLatch start = new CountDownLatch(1);
            var results = tasks.invokeAll(java.util.stream.IntStream.range(0,5).mapToObj(index -> (java.util.concurrent.Callable<Integer>) () -> {
                start.countDown();
                start.await();
                try {
                    jobs.submit("12","polish",UUID.randomUUID(),"context-"+index,polish("Requirements"));
                    return 202;
                } catch (ResponseStatusException failure) { return failure.getStatusCode().value(); }
            }).toList());
            int accepted = 0;
            for (var result : results) {
                int code = result.get(3,TimeUnit.SECONDS);
                if (code == 202) accepted++;
                else assertEquals(429,code);
            }
            assertEquals(2,accepted);
        }
        var existing = db.queryForObject("SELECT context_key FROM generated_content_jobs LIMIT 1", String.class);
        assertStatus(409, () -> jobs.submit("12","polish",UUID.randomUUID(),existing,polish("Different request")));
        assertEquals("QUEUED",jobs.submit("13","polish",UUID.randomUUID(),existing,polish("Another account")).status());
    }

    @Test void releasesDatabaseBeforeCallingModelAndAllowsRecoveryAfterFailure() throws Exception {
        UUID id = UUID.randomUUID();
        jobs.submit("12","polish",id,"test",polish("Initial text"));
        CountDownLatch running = new CountDownLatch(1), release = new CountDownLatch(1);
        when(model.generate(anyString(),anyString(),anyString(),anyInt())).thenAnswer(call -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            running.countDown();
            assertTrue(release.await(4,TimeUnit.SECONDS));
            throw new IllegalStateException("private failure detail");
        });
        try (var worker = Executors.newSingleThreadExecutor()) {
            var task = worker.submit(() -> jobs.run(id.toString()));
            try {
                assertTrue(running.await(4,TimeUnit.SECONDS));
                assertEquals("RUNNING",jobs.get("12",id).status());
                assertEquals("QUEUED",jobs.submit("12","polish",UUID.randomUUID(),"other",polish("New content")).status());
            } finally {
                release.countDown();
            }
            task.get(4,TimeUnit.SECONDS);
        }
        var failed = jobs.get("12",id);
        assertTrue(failed.retryable());
        assertEquals("FAILED",failed.status());
        assertFalse(failed.error().contains("private"));
        assertEquals("QUEUED",jobs.retry("12",id).status());
        assertEquals("QUEUED",jobs.retry("12",id).status());
        doReturn("Second attempt succeeds.").when(model).generate(anyString(),anyString(),anyString(),anyInt());
        jobs.run(id.toString());
        assertEquals("SUCCEEDED",jobs.get("12",id).status());
    }

    @Test void expiresStaleWorkersAndPurgesOnlyRetainedFinishedTasks() {
        UUID id = UUID.randomUUID();
        jobs.submit("12","polish",id,null,polish("Draft"));
        db.update("UPDATE generated_content_jobs SET status='RUNNING',started_at=CURRENT_TIMESTAMP(6) WHERE id=?",id.toString());
        jobs.expire();
        assertEquals("RUNNING",jobs.get("12",id).status());
        db.update("UPDATE generated_content_jobs SET started_at=TIMESTAMPADD(SECOND,-300,CURRENT_TIMESTAMP(6)) WHERE id=?",id.toString());
        jobs.expire();
        assertTrue(jobs.get("12",id).retryable());
        assertEquals("FAILED",jobs.get("12",id).status());
        db.update("UPDATE generated_content_jobs SET finished_at=TIMESTAMPADD(DAY,-8,CURRENT_TIMESTAMP(6)) WHERE id=?",id.toString());
        jobs.purge();
        assertStatus(404, () -> jobs.get("12",id));
    }

    @Test void outputsDeckFingerprintAndRejectsUnusableSlideJson() {
        UUID speech = UUID.randomUUID();
        String outline = "[{\"title\":\"研究设计\"}]";
        jobs.submit("12","speech",speech,"project-9",json.valueToTree(Map.of("title","Thesis","sourceText","Text","deckOutline",outline,"minutes",8)));
        when(model.generate(anyString(),anyString(),anyString(),anyInt())).thenReturn("Script follows the selected outline.");
        jobs.run(speech.toString());
        assertEquals(GenerationJobs.fingerprint(outline),jobs.get("12",speech).result().path("deckFingerprint").textValue());

        UUID slides = UUID.randomUUID();
        jobs.submit("12","slides",slides,"project-9",json.valueToTree(Map.of("title","Thesis","sourceText","Text","task","DEFENSE","minutes",8,"slideCount",8)));
        jobs.run(slides.toString());
        assertTrue(jobs.get("12",slides).retryable());
        when(model.generate(anyString(),anyString(),anyString(),anyInt())).thenReturn("{\"slides\":[{\"title\":\"Methods\"}]}");
        jobs.retry("12",slides);
        jobs.run(slides.toString());
        assertEquals("SUCCEEDED",jobs.get("12",slides).status());
    }

    @Test void thesisSnapshotUsesOwnersReferencesAndNeverOverwritesTheSection() {
        db.execute("CREATE TABLE projects(id BIGINT,owner_id BIGINT,project_type VARCHAR(40),title VARCHAR(300),language VARCHAR(2),discipline VARCHAR(120),degree_level VARCHAR(60),writing_requirements TEXT,template_requirements TEXT)");
        db.execute("CREATE TABLE project_sections(id BIGINT,project_id BIGINT,title VARCHAR(255),revision INT,content TEXT)");
        db.execute("CREATE TABLE library_references(id VARCHAR(36),title VARCHAR(500),authors VARCHAR(800),`year` INT,source VARCHAR(500),doi VARCHAR(200),owner VARCHAR(80))");
        db.execute("CREATE TABLE project_library_links(project_id BIGINT,reference_id VARCHAR(36))");
        db.execute("CREATE TABLE project_material_bundles(project_id BIGINT,revision INT,title VARCHAR(255),draft TEXT,sources_json TEXT,updated_at TIMESTAMP)");
        db.execute("CREATE TABLE project_materials(project_id BIGINT,id BIGINT,file_name VARCHAR(255),extracted_text TEXT)");
        db.update("INSERT INTO projects VALUES(2,12,'THESIS','Interview methods','EN','Education','Bachelor','Discuss ethics','School template')");
        db.update("INSERT INTO project_sections VALUES(5,2,'Sampling plan',3,'Existing draft')");
        db.update("INSERT INTO library_references VALUES ('abc','Owned record','Author',2024,'Journal','10.1000/example','12'),('def','Foreign record','Writer',2025,'Journal',NULL,'13')");
        db.update("INSERT INTO project_library_links VALUES (2,'abc'),(2,'def')");
        db.update("INSERT INTO project_materials VALUES(2,1,'Methods.txt','Observed materials')");
        UUID id = UUID.randomUUID();
        var input = json.valueToTree(Map.of("projectId",2,"sectionId",5,"requirements","Discuss recruitment"));
        assertStatus(404, () -> jobs.submit("13","thesis",UUID.randomUUID(),null,input));
        assertStatus(400, () -> jobs.submit("12","thesis",UUID.randomUUID(),"other",input));
        assertEquals("project-2-section-5",jobs.submit("12","thesis",id,null,input).context());
        db.update("UPDATE project_sections SET content='Changed after submission',revision=4 WHERE id=5");
        when(model.generate(eq("Interview methods"),eq("论文章节建议"),anyString(),anyInt())).thenAnswer(call -> {
            String prompt = call.getArgument(2);
            for (String text : List.of("Owned record","Observed materials","Existing draft","Discuss recruitment","Write in academic English"))
                assertTrue(prompt.contains(text),text);
            assertFalse(prompt.contains("Foreign record"));
            assertFalse(prompt.contains("Changed after submission"));
            return "Proposed sample selection.";
        });
        jobs.run(id.toString());
        var result = jobs.get("12",id).result();
        assertEquals(3,result.path("baseRevision").asInt());
        assertEquals("Proposed sample selection.",result.path("text").textValue());
        assertEquals("Changed after submission",db.queryForObject("SELECT content FROM project_sections WHERE id=5",String.class));
    }

    private JsonNode polish(String requirements) { return json.valueToTree(Map.of("mode","DRAFT","language","EN","requirements",requirements)); }
    private void assertStatus(int code, Runnable call) {
        assertEquals(code,assertThrows(ResponseStatusException.class,call::run).getStatusCode().value());
    }
}
