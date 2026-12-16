import { startWebSignIn } from "@/lib/web-signin";

export const dynamic = "force-dynamic";

export async function GET() {
  try {
    return startWebSignIn("gitplay_del_flow");
  } catch {
    console.error("[auth] deletion sign-in failed unexpectedly");
    return new Response("Something went wrong. Please try again.", { status: 500 });
  }
}
