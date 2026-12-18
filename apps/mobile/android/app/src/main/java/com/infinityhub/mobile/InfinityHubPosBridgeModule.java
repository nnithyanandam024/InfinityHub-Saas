package com.infinityhub.mobile;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.util.Base64;

import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.Promise;
import com.facebook.react.bridge.ReactApplicationContext;
import com.facebook.react.bridge.ReactContextBaseJavaModule;
import com.facebook.react.bridge.ReactMethod;
import com.facebook.react.bridge.ReadableArray;
import com.facebook.react.bridge.ReadableMap;
import com.facebook.react.bridge.WritableArray;
import com.facebook.react.bridge.WritableMap;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Custom Android Java Native Module providing:
 * 1. SHA-256 receipt tamper-proofing & AES-GCM local receipt payload sealing.
 * 2. Bluetooth SPP (RFCOMM) ESC/POS 58mm/80mm thermal receipt printer bridge.
 */
public class InfinityHubPosBridgeModule extends ReactContextBaseJavaModule {

    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final byte[] LOCAL_SEALING_KEY = "InfinityHubPOS2026OfflineAES256!".getBytes(StandardCharsets.UTF_8);
    private final ExecutorService printerExecutor = Executors.newSingleThreadExecutor();

    public InfinityHubPosBridgeModule(ReactApplicationContext reactContext) {
        super(reactContext);
    }

    @Override
    public String getName() {
        return "InfinityHubPosBridge";
    }

    @ReactMethod
    public void signReceiptPayload(String payloadJson, Promise promise) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(payloadJson.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }

            // Also encrypt offline receipt snapshot using AES-256-GCM
            byte[] iv = new byte[12];
            System.arraycopy(digest, 0, iv, 0, 12);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(LOCAL_SEALING_KEY, "AES"), new GCMParameterSpec(128, iv));
            byte[] sealed = cipher.doFinal(payloadJson.getBytes(StandardCharsets.UTF_8));

            WritableMap result = Arguments.createMap();
            result.putString("sha256", hex.toString());
            result.putString("sealedCipherBase64", Base64.encodeToString(sealed, Base64.NO_WRAP));
            result.putString("algorithm", "SHA-256+AES-256-GCM");
            promise.resolve(result);
        } catch (Exception e) {
            promise.reject("RECEIPT_SIGN_ERR", e.getMessage(), e);
        }
    }

    @ReactMethod
    public void verifyReceiptSignature(String payloadJson, String expectedSha256, Promise promise) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] actual = md.digest(payloadJson.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(actual.length * 2);
            for (byte b : actual) {
                hex.append(String.format("%02x", b));
            }
            boolean match = MessageDigest.isEqual(
                    hex.toString().getBytes(StandardCharsets.UTF_8),
                    expectedSha256.toLowerCase().getBytes(StandardCharsets.UTF_8)
            );
            promise.resolve(match);
        } catch (Exception e) {
            promise.reject("RECEIPT_VERIFY_ERR", e.getMessage(), e);
        }
    }

    @SuppressLint("MissingPermission")
    @ReactMethod
    public void listBondedThermalPrinters(Promise promise) {
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            WritableArray devices = Arguments.createArray();
            if (adapter == null || !adapter.isEnabled()) {
                promise.resolve(devices);
                return;
            }
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded != null) {
                for (BluetoothDevice device : bonded) {
                    WritableMap item = Arguments.createMap();
                    item.putString("name", device.getName() != null ? device.getName() : "Thermal Printer");
                    item.putString("address", device.getAddress());
                    devices.pushMap(item);
                }
            }
            promise.resolve(devices);
        } catch (SecurityException se) {
            promise.reject("BT_PERMISSION_DENIED", "Bluetooth permission required to list paired printers", se);
        } catch (Exception e) {
            promise.reject("BT_LIST_ERR", e.getMessage(), e);
        }
    }

    @ReactMethod
    public void buildEscPosPreview(ReadableMap receiptData, Promise promise) {
        try {
            byte[] escPosBytes = buildEscPosCommandBytes(receiptData);
            WritableMap out = Arguments.createMap();
            out.putInt("byteLength", escPosBytes.length);
            out.putString("base64", Base64.encodeToString(escPosBytes, Base64.NO_WRAP));
            promise.resolve(out);
        } catch (Exception e) {
            promise.reject("ESCPOS_BUILD_ERR", e.getMessage(), e);
        }
    }

    @SuppressLint("MissingPermission")
    @ReactMethod
    public void printEscPosReceipt(String macAddress, ReadableMap receiptData, Promise promise) {
        printerExecutor.execute(() -> {
            try {
                byte[] escPosBytes = buildEscPosCommandBytes(receiptData);
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter == null || !adapter.isEnabled()) {
                    promise.reject("BT_UNAVAILABLE", "Bluetooth is off or unavailable on this device");
                    return;
                }
                BluetoothDevice device = adapter.getRemoteDevice(macAddress);
                try (BluetoothSocket socket = device.createRfcommSocketToServiceRecord(SPP_UUID)) {
                    socket.connect();
                    OutputStream os = socket.getOutputStream();
                    os.write(escPosBytes);
                    os.flush();
                }
                WritableMap result = Arguments.createMap();
                result.putBoolean("printed", true);
                result.putInt("bytesSent", escPosBytes.length);
                promise.resolve(result);
            } catch (SecurityException se) {
                promise.reject("BT_PERMISSION_DENIED", "Bluetooth connect permission denied", se);
            } catch (Exception e) {
                promise.reject("BT_PRINT_ERR", e.getMessage(), e);
            }
        });
    }

    private byte[] buildEscPosCommandBytes(ReadableMap receiptData) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // ESC @ (Initialize printer)
        out.write(new byte[]{0x1B, 0x40});
        // ESC a 1 (Center align)
        out.write(new byte[]{0x1B, 0x61, 0x01});
        // ESC E 1 (Bold on)
        out.write(new byte[]{0x1B, 0x45, 0x01});

        String storeName = receiptData.hasKey("tenantName") ? receiptData.getString("tenantName") : "INFINITYHUB STORE";
        out.write((storeName + "\n").getBytes(StandardCharsets.UTF_8));
        // Bold off
        out.write(new byte[]{0x1B, 0x45, 0x00});

        String invoiceNo = receiptData.hasKey("invoiceNumber") ? receiptData.getString("invoiceNumber") : "INV-0001";
        out.write(("TAX INVOICE: " + invoiceNo + "\n").getBytes(StandardCharsets.UTF_8));
        out.write("--------------------------------\n".getBytes(StandardCharsets.UTF_8));

        // Left align
        out.write(new byte[]{0x1B, 0x61, 0x00});
        if (receiptData.hasKey("items")) {
            ReadableArray items = receiptData.getArray("items");
            if (items != null) {
                for (int i = 0; i < items.size(); i++) {
                    ReadableMap item = items.getMap(i);
                    if (item == null) continue;
                    String name = item.hasKey("productName") ? item.getString("productName") : "Item";
                    int qty = item.hasKey("quantity") ? item.getInt("quantity") : 1;
                    double total = item.hasKey("total") ? item.getDouble("total") : 0.0;
                    String line = String.format("%-18s x%-2d %8.2f\n",
                            name.length() > 18 ? name.substring(0, 18) : name, qty, total);
                    out.write(line.getBytes(StandardCharsets.UTF_8));
                }
            }
        }

        out.write("--------------------------------\n".getBytes(StandardCharsets.UTF_8));
        double grandTotal = receiptData.hasKey("grandTotal") ? receiptData.getDouble("grandTotal") : 0.0;
        out.write(new byte[]{0x1B, 0x45, 0x01});
        out.write(String.format("GRAND TOTAL:        INR %8.2f\n", grandTotal).getBytes(StandardCharsets.UTF_8));
        out.write(new byte[]{0x1B, 0x45, 0x00});

        if (receiptData.hasKey("signatureHash")) {
            String sig = receiptData.getString("signatureHash");
            if (sig != null && sig.length() >= 16) {
                out.write(("SIG: " + sig.substring(0, 16) + "...\n").getBytes(StandardCharsets.UTF_8));
            }
        }
        out.write("\nThank you for shopping!\n\n\n".getBytes(StandardCharsets.UTF_8));
        // GS V 66 0 (Partial cut)
        out.write(new byte[]{0x1D, 0x56, 0x42, 0x00});
        return out.toByteArray();
    }
}
