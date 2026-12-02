ALTER TABLE library_references
  ADD COLUMN type VARCHAR(40) NOT NULL DEFAULT 'document',
  ADD COLUMN volume VARCHAR(60),
  ADD COLUMN issue VARCHAR(60),
  ADD COLUMN pages VARCHAR(100),
  ADD COLUMN publisher VARCHAR(400),
  ADD COLUMN language VARCHAR(40),
  ADD COLUMN import_key VARCHAR(36),
  ADD CONSTRAINT uq_library_owner_import UNIQUE (owner, import_key);
