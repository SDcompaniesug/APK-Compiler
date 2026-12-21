import { downloadArtifact, completeArtifactDownload, json } from "../lib/_shared.js";
import { requireAuth } from "../lib/_auth.js";

export default async function handler(req,res) {
  try {
    const user = await requireAuth(req);
    // Legacy /api/download-complete is rewritten here with complete=1.
    if (req.method === "POST" || req.query?.complete === "1") {
      if (req.method !== "POST") return json(res,405,{error:"Use POST."});
      return json(res,200,await completeArtifactDownload(String(req.body?.id || ""),String(req.body?.file || ""),user.id));
    }
    if (req.method !== "GET") return json(res,405,{error:"Use GET or POST."});
    await downloadArtifact(req.query?.id,req.query?.file,res,req.headers?.range || null,user.id);
  } catch (error) {
    if (!res.headersSent) return json(res,error.statusCode || 500,{error:error?.message || "Download request failed."});
    res.destroy(error);
  }
}