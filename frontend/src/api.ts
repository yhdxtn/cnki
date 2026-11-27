import axios from 'axios';
export const api=axios.create({baseURL:import.meta.env.VITE_API_BASE_URL||'http://localhost:8080/api',timeout:30000});
export type ProjectPayload={title:string;projectType:string;discipline?:string;degreeLevel?:string;targetWords?:number;citationStyle?:string};
export const createProject=(payload:ProjectPayload)=>api.post('/projects',payload);
export const listProjects=()=>api.get('/projects');
