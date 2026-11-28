import * as crypto from 'node:crypto';

export interface ZegoTokenPayload {
  room_id: string;
  privilege: {
    1: 0 | 1; // 1 = loginRoom
    2: 0 | 1; // 2 = publishStream
  };
  stream_id_list: string[] | null;
}

function makeNonce(): number {
  return crypto.randomInt(-2147483648, 2147483647);
}

function makeRandomIv(): string {
  const chars = '0123456789abcdefghijklmnopqrstuvwxyz';
  let result = '';
  for (let i = 0; i < 16; i += 1) {
    result += chars.charAt(crypto.randomInt(0, chars.length));
  }
  return result;
}

function getAlgorithm(secret: string): 'aes-128-cbc' | 'aes-192-cbc' | 'aes-256-cbc' {
  const len = Buffer.byteLength(secret, 'utf8');
  if (len === 16) return 'aes-128-cbc';
  if (len === 24) return 'aes-192-cbc';
  if (len === 32) return 'aes-256-cbc';
  throw new Error(`Invalid ZEGO_SERVER_SECRET length (${len}). Expected 16, 24, or 32 bytes.`);
}

/**
 * Generates an official ZEGOCLOUD Token04 string entirely on the server.
 */
export function generateToken04(
  appId: number,
  userId: string,
  secret: string,
  effectiveTimeInSeconds: number,
  payload: ZegoTokenPayload
): string {
  if (!Number.isInteger(appId) || appId <= 0) {
    throw new Error('Invalid ZEGO_APP_ID');
  }
  if (!userId || typeof userId !== 'string') {
    throw new Error('Invalid userId');
  }
  if (!secret || typeof secret !== 'string') {
    throw new Error('Missing ZEGO_SERVER_SECRET');
  }
  if (!Number.isInteger(effectiveTimeInSeconds) || effectiveTimeInSeconds <= 0) {
    throw new Error('Invalid effectiveTimeInSeconds');
  }

  const createTime = Math.floor(Date.now() / 1000);
  const expireTime = createTime + effectiveTimeInSeconds;

  const tokenInfo = {
    app_id: appId,
    user_id: userId,
    nonce: makeNonce(),
    ctime: createTime,
    expire: expireTime,
    payload: JSON.stringify(payload),
  };

  const plainText = JSON.stringify(tokenInfo);
  const iv = makeRandomIv();
  const algorithm = getAlgorithm(secret);
  const cipher = crypto.createCipheriv(
    algorithm,
    Buffer.from(secret, 'utf8'),
    Buffer.from(iv, 'utf8')
  );
  const encrypted = Buffer.concat([cipher.update(plainText, 'utf8'), cipher.final()]);

  const b1 = Buffer.alloc(8);
  b1.writeBigInt64BE(BigInt(expireTime), 0);

  const b2 = Buffer.alloc(2);
  b2.writeUInt16BE(iv.length, 0);

  const b3 = Buffer.from(iv, 'utf8');

  const b4 = Buffer.alloc(2);
  b4.writeUInt16BE(encrypted.length, 0);

  const binaryToken = Buffer.concat([b1, b2, b3, b4, encrypted]);
  return `04${binaryToken.toString('base64')}`;
}
