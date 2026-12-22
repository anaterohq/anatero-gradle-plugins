// Uploads one release to https://maven.anatero.com. Run by action.yml, in a job with `id-token: write` in the
// `release` environment: GitHub's token for the job is the only credential, so there is no key to keep.
// Usage: node publish.mjs <folder publishToMavenLocal wrote to> <version>
import { createHash } from "node:crypto";
import { readdirSync, readFileSync } from "node:fs";
import { join, relative, sep } from "node:path";
import { pathToFileURL } from "node:url";

const UPLOAD = process.env.ANATERO_MAVEN_UPLOAD ?? "https://maven-upload.anatero.com";
const hash = (name, data) => createHash(name).update(data).digest("hex");

/** The files of the release in [dir], as Maven Central lays them out: each signed, with its MD5 and SHA-1. */
export function filesOf(dir, version) {
  const files = new Map();
  const modules = new Set();
  for (const entry of readdirSync(dir, { recursive: true, withFileTypes: true })) {
    if (!entry.isFile() || entry.name.startsWith("maven-metadata")) continue;
    const path = join(entry.parentPath, entry.name);
    const key = relative(dir, path).split(sep).join("/");
    if (!key.startsWith("com/anatero/")) throw new Error(`${key} is not under com.anatero`);
    if (key.split("/").at(-2) !== version) throw new Error(`${key} is not version ${version}`);
    const data = readFileSync(path);
    files.set(key, data);
    if (key.endsWith(".asc")) continue;
    files.set(`${key}.md5`, Buffer.from(hash("md5", data)));
    files.set(`${key}.sha1`, Buffer.from(hash("sha1", data)));
    modules.add(key.split("/").slice(0, -2).join("/"));
  }
  if (!modules.size) throw new Error(`${dir} has nothing to release`);
  for (const key of files.keys()) {
    if (!/\.(asc|md5|sha1)$/.test(key) && !files.has(`${key}.asc`)) throw new Error(`${key} is not signed`);
  }
  return { files, modules };
}

const numbers = (version) => version.split(/[.-]/).map((p) => (/^\d+$/.test(p) ? Number(p) : -1));
export function compare(a, b) {
  const [x, y] = [numbers(a), numbers(b)];
  for (let i = 0; i < Math.max(x.length, y.length); i++) if ((x[i] ?? 0) !== (y[i] ?? 0)) return (x[i] ?? 0) - (y[i] ?? 0);
  return a < b ? -1 : a > b ? 1 : 0;
}

/** maven-metadata.xml of [module] with [version] added to the versions [current] (its text now, or null) lists. */
export function metadata(module, version, current, now = new Date()) {
  const known = [...(current ?? "").matchAll(/<version>([^<]+)<\/version>/g)].map((m) => m[1]);
  const versions = [...new Set([...known, version])].sort(compare);
  const parts = module.split("/");
  const release = versions.filter((v) => !/[a-z]/i.test(v)).at(-1) ?? versions.at(-1);
  return `<?xml version="1.0" encoding="UTF-8"?>
<metadata>
  <groupId>${parts.slice(0, -1).join(".")}</groupId>
  <artifactId>${parts.at(-1)}</artifactId>
  <versioning>
    <latest>${versions.at(-1)}</latest>
    <release>${release}</release>
    <versions>
${versions.map((v) => `      <version>${v}</version>`).join("\n")}
    </versions>
    <lastUpdated>${now.toISOString().replace(/\D/g, "").slice(0, 14)}</lastUpdated>
  </versioning>
</metadata>
`;
}

let token, tokenAt = 0;
/** GitHub's token for this job, asked again every two minutes, since each lives for a few. */
function bearer() {
  if (Date.now() - tokenAt > 120_000) {
    tokenAt = Date.now();
    const { ACTIONS_ID_TOKEN_REQUEST_URL: url, ACTIONS_ID_TOKEN_REQUEST_TOKEN: key } = process.env;
    if (!url) throw new Error("No GitHub OIDC token here: the job needs `permissions: id-token: write`");
    token = fetch(`${url}&audience=${encodeURIComponent("https://maven-upload.anatero.com")}`, { headers: { Authorization: `Bearer ${key}` } })
      .then(async (r) => { if (!r.ok) throw new Error(`GitHub's OIDC token: ${r.status}`); return (await r.json()).value; });
  }
  return token;
}

/** Sends one file, trying again when the network or the server fails, never when the upload is refused. */
async function put(key, data) {
  for (let attempt = 1; ; attempt++) {
    let problem;
    try {
      const r = await fetch(`${UPLOAD}/${key}`, {
        method: "PUT", body: data,
        headers: { Authorization: `Bearer ${await bearer()}`, "X-Content-MD5": hash("md5", data) },
      });
      if (r.ok) { await r.arrayBuffer(); return; }
      problem = new Error(`${key}: ${r.status} ${(await r.text()).trim()}`);
      if (r.status < 500 && r.status !== 429) throw Object.assign(problem, { refused: true });
    } catch (e) {
      if (e.refused) throw e;
      problem = e;
    }
    if (attempt === 5) throw problem;
    await new Promise((done) => setTimeout(done, attempt * 1000));
  }
}

async function each(items, work, workers = 12) {
  const queue = [...items];
  await Promise.all(Array.from({ length: workers }, async () => { while (queue.length) await work(queue.shift()); }));
}

async function main([dir, version]) {
  const { files, modules } = filesOf(dir, version);
  const repo = process.env.GITHUB_REPOSITORY.split("/")[1];
  await each(files, ([key, data]) => put(key, data));
  // What the release holds, so publishing it to Maven Central later sends these files and builds nothing (central.mjs).
  const list = [...files].sort(([a], [b]) => (a < b ? -1 : 1)).map(([key, data]) => `${hash("sha256", data)}  ${key}\n`).join("");
  await put(`releases/${repo}/${version}.txt`, Buffer.from(list));
  // Last, so a version is listed only once all of it is there.
  await each(modules, async (module) => {
    const key = `${module}/maven-metadata.xml`;
    const current = await fetch(`${UPLOAD}/${key}`);
    if (!current.ok && current.status !== 404) throw new Error(`${key}: ${current.status}`);
    const xml = Buffer.from(metadata(module, version, current.ok ? await current.text() : null));
    await put(key, xml);
    for (const name of ["md5", "sha1", "sha256", "sha512"]) await put(`${key}.${name}`, Buffer.from(hash(name, xml)));
  });
  console.log(`Released ${modules.size} modules, ${files.size} files, version ${version}, to https://maven.anatero.com`);
}

if (import.meta.url === pathToFileURL(process.argv[1] ?? "").href) await main(process.argv.slice(2));
