import { startWebSignIn } from "@/lib/web-signin";

export const dynamic = "force-dynamic";

export async function GET() {
  try {
    return startWebSignIn("gitplay_admin_flow", ["ADMIN_GITHUB_IDS"]);
  } catch {
    console.error("[auth] admin sign-in failed unexpectedly");
    return new Response("Something went wrong. Please try again.", { status: 500 });
  }
}
