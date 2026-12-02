const fs = require('node:fs');
const path = require('node:path');

const root = process.argv[2] || path.resolve(__dirname, '..');
const controllers = path.join(root, 'src/main/java/com/dulich/ticketmanagement/controller');
const persistence = /\b(?:com\.dulich\.ticketmanagement\.repository|javax\.sql|java\.sql|jakarta\.persistence|org\.springframework\.(?:jdbc|data\.jpa|data\.repository))\./;
const files = fs.readdirSync(controllers).filter(name => name.endsWith('.java'));
const violations = files.filter(name => persistence.test(fs.readFileSync(path.join(controllers, name), 'utf8')));

if (violations.length) {
  for (const name of violations) console.error(`FAIL ${name} depends directly on persistence.`);
  process.exitCode = 1;
} else {
  console.log(`PASS ${files.length} controllers use no direct repository, JDBC, or JPA dependency.`);
}
