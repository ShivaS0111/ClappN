import fs from 'node:fs';

const schemaPath = process.argv[2];
const seedPath = process.argv[3];
const dest = process.argv[4];
const schema = fs.readFileSync(schemaPath, 'utf8');
const seed = fs.readFileSync(seedPath, 'utf8');

const booleanCols = new Map();
for (const match of schema.matchAll(/CREATE TABLE `([^`]+)` \(([\s\S]*?)\) ENGINE=/g)) {
  const table = match[1];
  const cols = new Set();
  for (const line of match[2].split('\n')) {
    const col = line.match(/^\s*`([^`]+)`\s+(tinyint\(1\)|bit\(1\))/i);
    if (col) cols.add(col[1]);
  }
  if (cols.size) booleanCols.set(table, cols);
}

function splitValues(tuple) {
  const values = [];
  let cur = '';
  let quote = false;
  for (let i = 0; i < tuple.length; i++) {
    const ch = tuple[i];
    if (quote) {
      cur += ch;
      if (ch === "'" && tuple[i + 1] === "'") {
        cur += tuple[++i];
      } else if (ch === '\\' && i + 1 < tuple.length) {
        cur += tuple[++i];
      } else if (ch === "'") {
        quote = false;
      }
    } else if (ch === "'") {
      quote = true;
      cur += ch;
    } else if (ch === ',') {
      values.push(cur.trim());
      cur = '';
    } else {
      cur += ch;
    }
  }
  if (cur.trim()) values.push(cur.trim());
  return values;
}

function convertMysqlLiteral(value) {
  if (!(value.startsWith("'") && value.endsWith("'"))) return value;
  let inner = '';
  for (let i = 1; i < value.length - 1; i++) {
    const ch = value[i];
    if (ch === '\\' && i + 1 < value.length - 1) {
      const next = value[++i];
      inner += next === 'n' ? '\n' : next === 'r' ? '\r' : next === 't' ? '\t' : next;
    } else if (ch === "'" && value[i + 1] === "'") {
      inner += "'";
      i++;
    } else {
      inner += ch;
    }
  }
  return `'${inner.replaceAll("'", "''")}'`;
}

function convertTuple(table, columns, tuple) {
  const values = splitValues(tuple).map(convertMysqlLiteral);
  const bools = booleanCols.get(table) || new Set();
  return `(${values.map((value, i) => {
    if (!bools.has(columns[i])) return value;
    if (value === '0' || value === "'0'" || value === "b'0'" || /^_binary\s+'\\0'$/.test(value) || /^_binary\s+'\x00'$/.test(value)) return 'FALSE';
    if (value === '1' || value === "'1'" || value === "b'1'" || /^_binary\s+'/.test(value)) return 'TRUE';
    return value;
  }).join(',')})`;
}

const out = [
  '-- Configuration seed converted from the current MySQL development database.',
  '-- Operational tenant data is intentionally omitted.',
];

const inserts = [...seed.matchAll(/INSERT INTO `([^`]+)` \(([^)]+)\) VALUES\s*([\s\S]*?);/g)];
const identityTables = process.argv[5] !== 'no-setval'
  ? new Set([...schema.matchAll(/CREATE TABLE `([^`]+)` \(([\s\S]*?)\) ENGINE=/g)]
      .filter((match) => /PRIMARY KEY \(`id`\)/.test(match[2]) && /`id` bigint/.test(match[2]))
      .map((match) => match[1]))
  : new Set();

for (const match of inserts) {
  const table = match[1];
  const columns = [...match[2].matchAll(/`([^`]+)`/g)].map((m) => m[1]);
  const body = match[3].trim();
  const tuples = [];
  let depth = 0;
  let start = -1;
  let quote = false;
  for (let i = 0; i < body.length; i++) {
    const ch = body[i];
    if (quote) {
      if (ch === "'" && body[i + 1] === "'") i++;
      else if (ch === '\\') i++;
      else if (ch === "'") quote = false;
      continue;
    }
    if (ch === "'") quote = true;
    else if (ch === '(') {
      if (depth === 0) start = i + 1;
      depth++;
    } else if (ch === ')') {
      depth--;
      if (depth === 0) tuples.push(body.slice(start, i));
    }
  }
  const quotedCols = columns.map((c) => `"${c}"`).join(', ');
  out.push(`INSERT INTO "${table}" (${quotedCols}) VALUES\n${tuples.map((t) => convertTuple(table, columns, t)).join(',\n')};`);
}

for (const table of [...identityTables].sort()) {
  out.push(`SELECT setval(pg_get_serial_sequence('"${table}"', 'id'), COALESCE((SELECT MAX(id) FROM "${table}"), 1), (SELECT MAX(id) FROM "${table}") IS NOT NULL);`);
}

fs.writeFileSync(dest, `${out.join('\n\n')}\n`);
console.log(`Wrote ${dest} with ${inserts.length} insert statements`);
