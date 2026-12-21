import { neon } from "@neondatabase/serverless";
import { json } from "../lib/_shared.js";
export default async function handler(req,res){
 if(req.method!=="POST") return json(res,405,{error:"Use POST."});
 if(!process.env.RUNNER_SHARED_SECRET || req.headers.authorization!=="Bearer "+process.env.RUNNER_SHARED_SECRET) return json(res,401,{error:"Unauthorized."});
 try{
  const body=req.body||{},id=String(body.jobId||"");
  if(!/^[a-f0-9]{32}$/.test(id)) return json(res,400,{error:"Invalid job ID."});
  const sql=neon(process.env.DATABASE_URL);
  if(body.state==="failed"){
   const error=String(body.error||"GitHub Actions build failed.").slice(0,12000);
   await sql.query("UPDATE build_jobs SET state='failed',error=$1,updated_at=now() WHERE id=$2 AND state IN ('queued','building')",[error,id]);
   return json(res,200,{success:true,state:"failed"});
  }
  if(body.state!=="complete" || !body.artifacts || typeof body.artifacts!=="object") return json(res,400,{error:"Invalid runner result."});
  const artifacts={};
  for(const kind of ["apk","aab"]){
   const item=body.artifacts[kind];
   if(!item) continue;
   const size=Number(item.size);
   if(!Number.isSafeInteger(size)||size<=0||size>500*1024*1024) return json(res,400,{error:"Invalid artifact size."});
   artifacts[kind]={size,url:"/api/download?id="+id+"&file="+kind,storageKey:"temporary/builds/"+id+"/"+kind+(kind==="apk"?".apk":".aab"),expiresAt:Date.now()+7*24*60*60*1000};
  }
  if(!Object.keys(artifacts).length) throw new Error("No build artifacts were reported.");
  if(body.appName) artifacts.appName=String(body.appName).slice(0,120);
  const updated=await sql.query("UPDATE build_jobs SET state='complete',artifacts=$1::jsonb,error=NULL,updated_at=now() WHERE id=$2 AND state IN ('queued','building') RETURNING id",[JSON.stringify(artifacts),id]);
  if(!updated.length) return json(res,409,{error:"Build is no longer active."});
  return json(res,200,{success:true,state:"complete",artifacts});
 }catch(e){return json(res,500,{error:e?.message||"Could not save build result."});}
}
