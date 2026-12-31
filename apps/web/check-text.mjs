// Finds texts without an Arabic version. No API or browser is needed.
import { strict as assert } from 'node:assert';
import { readdirSync, readFileSync } from 'node:fs';

const root = new URL('./src/app/', import.meta.url);
const read = file => readFileSync(new URL(file, root), 'utf8').replaceAll('\r', '');
// The old page without a link in the menu stays in English.
const files = readdirSync(root, {recursive: true}).map(file => file.replaceAll('\\', '/'))
  .filter(file => !/^(applications|language)\/|\.spec\.ts$/.test(file));
const STRING = /'((?:[^'\\\n]|\\.)*)'/g;
const strings = text => [...text.matchAll(STRING)].map(match => match[1]);

const arabic = new Map([...read('language/arabic.ts').matchAll(/^ {2}'([^']+)':\s*'([^']+)',?$/gm)].map(match => [match[1], match[2]]));
const missing = new Set();
const code = files.filter(file => file.endsWith('.ts')).map(read).join('\n');
const templates = files.filter(file => file.endsWith('.html')).map(read);
templates.push(...[...code.matchAll(/template: `([\s\S]*?)`/g)].map(match => match[1]));

for (const template of templates) {
  // Every text that passes through the translation pipe.
  for (const [expression] of template.matchAll(/(?<=\{\{|=")(?:(?!\}\}|">)[^"]|"(?!>))*?\| tr\b/g)) {
    for (const text of strings(expression)) if (/[A-Z][a-z]|^\/|^or/.test(text) && !arabic.has(text)) missing.add(text);
  }
  // Every text that does not.
  const plain = template.replace(/<!--[\s\S]*?-->/g, '').replace(/\{\{[\s\S]*?\}\}/g, '').replace(/<[^>]*>/g, '\n')
    .replace(/@(if|else|for|let|switch|case|defer|empty)[^{\n]*[{;]/g, '\n');
  for (const line of plain.split('\n')) {
    const text = line.trim();
    if (/[A-Za-z]{2}/.test(text) && !/^(JobHub|· Google|aitrainer\.work|\(?CC BY 4\.0\)?|&(copy|nbsp|zwnj);.*)/.test(text)) missing.add('(not translated) ' + text);
  }
  for (const [, name, text] of template.matchAll(/\s(placeholder|title|aria-label|alt)="([^"]*[A-Za-z]{2}[^"]*)"/g)) {
    if (!/^(JobHub|name@example\.com)/.test(text)) missing.add(`(not translated) ${name}: ${text}`);
  }
}
// Messages and page names that the code hands to a page.
for (const [, line] of code.matchAll(/^(.*(?:essage|rror|otice|title:|name:|waiting \?|\? '|: ').*)$/gm)) {
  for (const text of strings(line)) if (/^[A-Z][^/]* [^/]*[.?]$/.test(text) && !arabic.has(text)) missing.add(text);
}
for (const [, title] of code.matchAll(/title: '([^']+)'/g)) if (!arabic.has(title) && title !== 'My Applications') missing.add(title);
assert.deepEqual([...missing], [], 'Add these to src/app/language/arabic.ts');

const used = templates.join('\n') + code;
// Names that only the server sends.
const languages = read('language/arabic.ts').split('// Languages that')[1].split("'Register at")[0];
const unused = [...arabic.keys()].filter(text => !used.includes(`'${text}'`) && !languages.includes(`'${text}':`) && !/^(Freelance|Contract|Hourly|Per Task|Per Recorded Hour|Per Project|Part Time|Full Time|Worldwide|Anywhere in the World|Bachelor|Master|PhD)$/.test(text));
assert.deepEqual(unused, [], 'Nothing uses these any more');
for (const [english, text] of arabic) assert.deepEqual(text.match(/\{\d\}/g), english.match(/\{\d\}/g), english);
console.log(`Verified ${arabic.size} Arabic texts.`);
