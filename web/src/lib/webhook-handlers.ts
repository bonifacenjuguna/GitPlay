export interface HandlerResult {
  status: number;
  body: Record<string, unknown>;
}

type Payload = Record<string, unknown>;
type Handler = (payload: Payload, ctx: { delivery: string }) => HandlerResult | Promise<HandlerResult>;

function actionOf(payload: Payload): string {
  return typeof payload.action === "string" && /^[a-z_]{1,64}$/.test(payload.action) ? payload.action : "-";
}

/**
 * Event registry. Add new GitHub events here.
 * Handlers must not persist or log user data: only event name, action and delivery id.
 */
const handlers: Record<string, Handler> = {
  ping: () => ({ status: 200, body: { ok: true, message: "pong" } }),

  installation: (payload, { delivery }) => {
    console.info(`[webhook] installation action=${actionOf(payload)} delivery=${delivery}`);
    return { status: 200, body: { ok: true } };
  },

  installation_repositories: (payload, { delivery }) => {
    console.info(`[webhook] installation_repositories action=${actionOf(payload)} delivery=${delivery}`);
    return { status: 200, body: { ok: true } };
  },

  github_app_authorization: (payload, { delivery }) => {
    // Sent when a user revokes the app's authorization. Nothing is stored server-side.
    console.info(`[webhook] github_app_authorization action=${actionOf(payload)} delivery=${delivery}`);
    return { status: 200, body: { ok: true } };
  },
};

export async function handleEvent(event: string, payload: Payload, delivery: string): Promise<HandlerResult> {
  const handler = Object.hasOwn(handlers, event) ? handlers[event] : undefined;
  if (!handler) return { status: 202, body: { ok: true, handled: false } };
  return handler(payload, { delivery });
}
