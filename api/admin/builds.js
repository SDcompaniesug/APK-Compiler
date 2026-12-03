import { listAdminBuilds, deleteAdminBuild, json } from "../../lib/_shared.js";
import { requireAdmin } from "../../lib/_auth.js";

export default async function handler(req,res) {
  try {
    await requireAdmin(req);
    if (req.method === "GET") return json(res,200,{builds:await listAdminBuilds()});
    if (req.method === "DELETE") return json(res,200,await deleteAdminBuild(String(req.query?.id || "")));
    return json(res,405,{error:"Use GET or DELETE."});
  } catch (error) {
    return json(res,error.statusCode || 500,{error:error?.message || "Admin build archive request failed."});
  }
}