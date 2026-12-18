/**
 * Cloud Functions Merfix Kendali.
 *
 * Tahap 4: onAppInstallRequest — saat HP anak melaporkan aplikasi baru (status "pending"),
 * kirim notifikasi FCM ke semua HP orang tua yang terdaftar di users/{parentUid}.fcmTokens.
 * Notifikasi dibangun oleh aplikasi (pesan data-only) supaya bisa punya tombol Izinkan / Tolak.
 */
import { initializeApp } from "firebase-admin/app";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { setGlobalOptions } from "firebase-functions/v2";
import { onDocumentCreated } from "firebase-functions/v2/firestore";
import * as logger from "firebase-functions/logger";

initializeApp();
// Samakan dengan lokasi database Firestore (Jakarta).
setGlobalOptions({ region: "asia-southeast2", maxInstances: 2 });

const db = getFirestore();

export const onAppInstallRequest = onDocumentCreated(
  "devices/{deviceId}/apps/{pkg}",
  async (event) => {
    const app = event.data?.data();
    if (!app || app.status !== "pending") return;

    const { deviceId, pkg } = event.params;
    const device = (await db.doc(`devices/${deviceId}`).get()).data();
    if (!device?.parentUid) return;

    const userRef = db.doc(`users/${device.parentUid}`);
    const tokens: string[] = (await userRef.get()).get("fcmTokens") ?? [];
    if (tokens.length === 0) {
      logger.info("Tidak ada token FCM orang tua", { parentUid: device.parentUid });
      return;
    }

    const res = await getMessaging().sendEachForMulticast({
      tokens,
      data: {
        type: "install_request",
        deviceId,
        pkg,
        label: String(app.label ?? pkg),
        deviceName: String(device.name ?? "HP anak"),
      },
      android: { priority: "high", ttl: 24 * 60 * 60 * 1000 },
    });

    // Bersihkan token yang sudah tidak berlaku.
    const invalid = res.responses
      .map((r, i) => (!r.success &&
        ["messaging/registration-token-not-registered", "messaging/invalid-registration-token"]
          .includes(r.error?.code ?? "") ? tokens[i] : null))
      .filter((t): t is string => t !== null);
    if (invalid.length > 0) {
      await userRef.update({ fcmTokens: FieldValue.arrayRemove(...invalid) });
    }
    logger.info("Notifikasi install terkirim", { deviceId, pkg, sukses: res.successCount });
  },
);
