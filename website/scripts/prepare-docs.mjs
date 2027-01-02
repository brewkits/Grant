// Copies the Markdown in the repository into website/src, so that docs/ stays the only source.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const websiteRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const repoRoot = path.resolve(websiteRoot, '..');
const srcRoot = path.join(websiteRoot, 'src');
const publicDir = path.join(srcRoot, 'public');
const GITHUB = 'https://github.com/brewkits/Grant';

const EXCLUDED = ['docs/internal/', 'docs/images/'];
const ROOT_PAGES = { 'CHANGELOG.md': 'changelog.md', 'ROADMAP.md': 'roadmap.md', 'SUPPORT.md': 'support.md' };

// Repository path of a Markdown file -> path of the page under website/src (null: not on the site).
function pageFor(repoPath) {
  if (ROOT_PAGES[repoPath]) return ROOT_PAGES[repoPath];
  if (!repoPath.startsWith('docs/') || !repoPath.endsWith('.md')) return null;
  if (EXCLUDED.some((prefix) => repoPath.startsWith(prefix))) return null;
  return repoPath.replace(/^docs\//, 'guide/').replace(/README\.md$/, 'index.md');
}

// Relative links must work on GitHub and on the site. Anything outside the site points to GitHub.
function rewriteLinks(markdown, repoPath, page) {
  return markdown.replace(/\]\((?!https?:|mailto:|#|\/)([^)\s]+)\)/g, (match, link) => {
    const [target, anchor] = link.split('#');
    const resolved = path.posix.normalize(path.posix.join(path.posix.dirname(repoPath), target));
    const suffix = anchor ? `#${anchor}` : '';
    const linked = pageFor(resolved);
    if (linked && fs.existsSync(path.join(repoRoot, resolved))) {
      let relative = path.posix.relative(path.posix.dirname(page), linked);
      if (!relative.startsWith('.')) relative = `./${relative}`;
      return `](${relative}${suffix})`;
    }
    const absolute = path.join(repoRoot, resolved);
    if (!fs.existsSync(absolute)) return match; // left for the dead link check
    const kind = fs.statSync(absolute).isDirectory() ? 'tree' : 'blob';
    return `](${GITHUB}/${kind}/main/${resolved}${suffix})`;
  });
}

function writePage(repoPath) {
  const page = pageFor(repoPath);
  if (!page) return;
  const out = path.join(srcRoot, page);
  fs.mkdirSync(path.dirname(out), { recursive: true });
  const markdown = fs.readFileSync(path.join(repoRoot, repoPath), 'utf8');
  fs.writeFileSync(out, rewriteLinks(markdown, repoPath, page));
}

function walk(dir) {
  for (const entry of fs.readdirSync(path.join(repoRoot, dir), { withFileTypes: true })) {
    const repoPath = `${dir}/${entry.name}`;
    if (entry.isDirectory()) walk(repoPath);
    else writePage(repoPath);
  }
}

fs.rmSync(path.join(srcRoot, 'guide'), { recursive: true, force: true });
walk('docs');
Object.keys(ROOT_PAGES).forEach(writePage);

fs.rmSync(publicDir, { recursive: true, force: true });
fs.mkdirSync(path.join(publicDir, 'assets'), { recursive: true });
fs.cpSync(path.join(repoRoot, 'assets'), path.join(publicDir, 'assets'), { recursive: true });
fs.writeFileSync(path.join(publicDir, '.nojekyll'), '');

// The API reference comes from `./gradlew dokkaGenerate`.
const dokka = path.join(repoRoot, 'build', 'dokka', 'html');
if (fs.existsSync(dokka)) {
  fs.cpSync(dokka, path.join(publicDir, 'api'), { recursive: true });
} else if (process.env.CI) {
  throw new Error('API reference missing: run ./gradlew dokkaGenerate first');
} else {
  console.warn('No build/dokka/html: the API link will not work in this local build.');
}
