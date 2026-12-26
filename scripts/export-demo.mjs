// Export the same board with the local search engine for a static web host.
import { cpSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const src = fileURLToPath(new URL('../src/main/resources/static/', import.meta.url));
const out = process.argv[2] || 'target/demo';
mkdirSync(out, { recursive: true });
const page = readFileSync(join(src, 'visualize.html'), 'utf8');
const html = page.replace(/<script src="[^"]+stomp\.umd\.min\.js"><\/script>/,
  '<script src="browser-solver.js"></script>');
if (html === page) throw new Error('Missing STOMP script');
for (const name of ['fonts', 'browser-solver.js', 'puzzles.js', 'courses.js', 'board.js']) {
  cpSync(join(src, name), join(out, name), { recursive: true });
}
writeFileSync(join(out, 'visualize.html'), html);
