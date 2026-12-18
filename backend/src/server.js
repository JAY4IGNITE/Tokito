import { MongoClient } from 'mongodb';
import { initializeApp, cert } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { pino } from 'pino';
import { createApp } from './app.js';
import { sweepOrphanBackups } from './backup.js';

const logger = pino({ level: process.env.LOG_LEVEL ?? 'info' });

function required(name) {
  const value = process.env[name];
  if (!value) {
    logger.fatal(`Missing required environment variable ${name}`);
    process.exit(1);
  }
  return value;
}

const mongoUri = required('MONGODB_URI');
const maxBackupBytes = Number(process.env.MAX_BACKUP_BYTES) || 52428800;
const port = Number(process.env.PORT) || 8080;

const supabaseUrl = process.env.SUPABASE_URL?.replace(/\/+$/, '');
const supabaseKey = process.env.SUPABASE_PUBLISHABLE_KEY || process.env.SUPABASE_ANON_KEY;

let verifyToken;
if (supabaseUrl && supabaseKey) {
  logger.info('Using Supabase Auth token verification');
  verifyToken = async (idToken) => {
    const res = await fetch(`${supabaseUrl}/auth/v1/user`, {
      headers: {
        Authorization: `Bearer ${idToken}`,
        apikey: supabaseKey,
      },
    });
    if (!res.ok) throw new Error(`Supabase auth failed (${res.status})`);
    const user = await res.json();
    if (!user?.id) throw new Error('Supabase user payload missing id');
    return {
      uid: user.id,
      email: user.email ?? null,
      email_verified: Boolean(user.email_confirmed_at),
      name: user.user_metadata?.full_name || user.user_metadata?.name || null,
      firebase: { sign_in_provider: user.app_metadata?.provider || 'email' },
    };
  };
} else {
  const projectId = required('FIREBASE_PROJECT_ID');
  const serviceAccountB64 = process.env.FIREBASE_SERVICE_ACCOUNT_BASE64;
  let checkRevoked = false;
  if (serviceAccountB64) {
    const serviceAccount = JSON.parse(Buffer.from(serviceAccountB64, 'base64').toString('utf8'));
    if (serviceAccount.project_id !== projectId) {
      logger.fatal(`FIREBASE_SERVICE_ACCOUNT_BASE64 is for project ${serviceAccount.project_id}, not ${projectId}`);
      process.exit(1);
    }
    initializeApp({ credential: cert(serviceAccount), projectId });
    checkRevoked = true;
  } else {
    initializeApp({ projectId });
    logger.info('No service account: ID tokens are verified, revocation is not checked');
  }
  const firebaseAuth = getAuth();
  verifyToken = (idToken) => firebaseAuth.verifyIdToken(idToken, checkRevoked);
}

const client = new MongoClient(mongoUri, { maxPoolSize: 10 });
await client.connect();
const db = client.db(process.env.MONGODB_DB || 'tokito');

const app = createApp({ db, verifyToken, logger, maxBackupBytes });
const server = app.listen(port, () => logger.info({ port }, 'tokito-backend listening'));
server.requestTimeout = 15 * 60_000; // allow a 50 MB upload over a slow mobile link

// Reclaims storage from uploads that crashed halfway; failures only mean it runs again next hour.
const sweeper = setInterval(() => {
  sweepOrphanBackups(db).then((n) => n && logger.info({ removed: n }, 'swept orphan backups')).catch((err) => logger.warn({ err }, 'orphan sweep failed'));
}, 60 * 60_000);
sweeper.unref();

let shuttingDown = false;
function shutdown(signal) {
  if (shuttingDown) return;
  shuttingDown = true;
  logger.info({ signal }, 'shutting down');
  setTimeout(() => process.exit(1), 25_000).unref(); // Render sends SIGKILL ~30 s after SIGTERM
  server.close(async () => {
    await client.close().catch(() => {});
    process.exit(0);
  });
  server.closeIdleConnections();
}
process.on('SIGTERM', shutdown);
process.on('SIGINT', shutdown);
