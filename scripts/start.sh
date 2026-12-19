#!/bin/sh
# One command to run the laptop agent: installs, creates agent/.env with random secrets on first run, tests, starts.
# Needs Node 20+. Run as root/administrator if you want it to edit the real hosts file.
set -e
cd "$(dirname "$0")/../agent"
[ -d node_modules ] || npm install --no-audit --no-fund
if [ ! -f .env ]; then
  rand() { node -e "console.log(require('crypto').randomBytes(24).toString('hex'))"; }
  sed -e "s/^JWT_SECRET=.*/JWT_SECRET=$(rand)/" -e "s/^HMAC_PEPPER=.*/HMAC_PEPPER=$(rand)/" -e "s/^ADMIN_PASSWORD=.*/ADMIN_PASSWORD=$(rand)/" -e "s/^OWNER_PASSWORD=.*/OWNER_PASSWORD=$(rand)/" .env.example > .env
  echo "Created agent/.env. The first admin password is in that file."
fi
npm test --silent
exec npm start
