// The app's one permanent address. Page loads from a browser get the web app (web/, built into
// ../web/dist and served as static assets); every other request, WebSocket upgrades included, is passed
// through to whichever host runs the server now (BACKEND_URL in wrangler.jsonc). Moving hosts is a config
// change here instead of a new app build, and shared /join, /m and /t links keep working.

// Server pages a browser opens directly, which stay with the server.
const SERVER_PAGES = [/^\/overlay\//, /^\/preview\//, /^\/m\/[^/]+\/overlay\.json$/, /^\/\.well-known\//, /^\/images\//, /^\/health$/];

// Shared links whose server page names the match or tournament in its title and Open Graph tags.
const PREVIEW_PAGES = [/^\/m\/[^/]+\/?$/, /^\/t\/[^/]+\/?$/, /^\/join\/[^/]+\/?$/];
// The web app's team and player pages. Those paths are the app's signed-in API on the server, so preview fetchers
// get the server's /preview/teams/{id} and /preview/players/{id} pages instead.
const PREVIEW_REWRITES = [/^\/(teams|players)\/([^/]+)\/?$/];
// Link-preview fetchers (WhatsApp, Facebook, Telegram, Slack, Discord, X, LinkedIn, iMessage and the like). They don't run
// the web app's JavaScript, so they get the server's page for a shared link instead.
// Bot names only: in-app browsers (Pinterest, LinkedIn, Telegram) carry their app name and must still get the web app.
const PREVIEW_BOTS = /WhatsApp|facebookexternalhit|Facebot|TelegramBot|Slackbot|Discordbot|Twitterbot|LinkedInBot|SkypeUriPreview|redditbot|Pinterestbot|Pinterest\/0\.|vkShare|Embedly|iMessage/i;

const isPreviewBot = (request) => PREVIEW_BOTS.test(request.headers.get("User-Agent") ?? "");

/** The server page a link-preview fetcher gets for a web app page that has no server page of its own, or null. */
function previewPath(request, url) {
  if (request.method !== "GET" && request.method !== "HEAD") return null;
  if (!isPreviewBot(request)) return null;
  const match = PREVIEW_REWRITES.map((page) => url.pathname.match(page)).find(Boolean);
  return match ? `/preview/${match[1]}/${match[2]}` : null;
}

// The privacy policy, terms and account-deletion page (web/public): plain files, served to anyone, since Google Play's
// checks fetch them without asking for HTML the way a browser does.
const LEGAL_PAGES = /^\/(privacy|terms|delete-account)(\.html)?\/?$|^\/legal\.css$/;

/** A browser loading a page or one of the web app's files, rather than the app or the web app calling the API. */
function isWebApp(request, url) {
  if (request.method !== "GET" && request.method !== "HEAD") return false;
  if (request.headers.get("Upgrade")) return false;
  if (SERVER_PAGES.some((page) => page.test(url.pathname))) return false;
  if (isPreviewBot(request) && PREVIEW_PAGES.some((page) => page.test(url.pathname))) return false;
  if (/^\/(assets|fonts)\//.test(url.pathname) || url.pathname === "/icon.svg") return true;
  return request.headers.get("Sec-Fetch-Mode") === "navigate" || (request.headers.get("Accept") ?? "").includes("text/html");
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const preview = previewPath(request, url);
    if (preview) return fetch(new Request(new URL(preview, env.BACKEND_URL), request));
    if ((request.method === "GET" || request.method === "HEAD") && LEGAL_PAGES.test(url.pathname)) return env.ASSETS.fetch(request);
    // Unknown paths fall back to index.html, so the web app's router can show them.
    if (isWebApp(request, url)) return env.ASSETS.fetch(request);
    const target = new URL(url.pathname + url.search, env.BACKEND_URL);
    // Copies the method, headers, body and the incoming request's manual redirect mode, so the
    // server's redirects reach the app as they are rather than being followed here.
    return fetch(new Request(target, request));
  },
};
