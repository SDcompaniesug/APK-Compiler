import { completeArtifactDownload, json } from "../lib/_shared.js";
import { requireAuth } from "../lib/_auth.js";

export default async function handler(req,res) {
  if (req.method !== "POST") return json(res,405,{error:"Use POST."});
  try {
    const user = await requireAuth(req);
    return json(res,200,await completeArtifactDownload(String(req.body?.id || ""),String(req.body?.file || ""),user.id));
  } catch (error) {
    return json(res,error.statusCode || 500,{error:error?.message || "Could not finalize artifact download."});
  }
}