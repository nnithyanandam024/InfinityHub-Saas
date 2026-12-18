package com.infinityhub.mobile;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.Promise;
import com.facebook.react.bridge.ReactApplicationContext;
import com.facebook.react.bridge.ReactContextBaseJavaModule;
import com.facebook.react.bridge.ReactMethod;
import com.facebook.react.bridge.ReadableArray;
import com.facebook.react.bridge.ReadableMap;
import com.facebook.react.bridge.WritableArray;
import com.facebook.react.bridge.WritableMap;

/**
 * React Native NativeModule providing synchronous-safe SQLite caching for offline product lookup
 * and idempotent PENDING_SYNC POS bill queuing.
 */
public class OfflineSqliteModule extends ReactContextBaseJavaModule {

    private final InfinityHubDbHelper dbHelper;

    public OfflineSqliteModule(ReactApplicationContext reactContext) {
        super(reactContext);
        this.dbHelper = new InfinityHubDbHelper(reactContext);
    }

    @Override
    public String getName() {
        return "OfflineSqliteModule";
    }

    @ReactMethod
    public void upsertProducts(String tenantId, ReadableArray products, Promise promise) {
        try {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            db.beginTransaction();
            try {
                for (int i = 0; i < products.size(); i++) {
                    ReadableMap p = products.getMap(i);
                    if (p == null) continue;
                    ContentValues cv = new ContentValues();
                    cv.put("id", p.getString("id"));
                    cv.put("tenant_id", tenantId);
                    cv.put("sku", p.hasKey("sku") ? p.getString("sku") : "");
                    cv.put("barcode", p.hasKey("barcode") ? p.getString("barcode") : "");
                    cv.put("name", p.getString("name"));
                    cv.put("selling_price", p.hasKey("sellingPrice") ? p.getDouble("sellingPrice") : 0.0);
                    cv.put("tax_rate", p.hasKey("taxRate") ? p.getDouble("taxRate") : 5.0);
                    cv.put("stock_quantity", p.hasKey("stockQuantity") ? p.getInt("stockQuantity") : 0);
                    cv.put("unit", p.hasKey("unit") ? p.getString("unit") : "pcs");
                    cv.put("category_id", p.hasKey("categoryId") ? p.getString("categoryId") : "");
                    cv.put("payload_json", p.hasKey("payloadJson") ? p.getString("payloadJson") : "{}");
                    cv.put("updated_at", p.hasKey("updatedAt") ? p.getString("updatedAt") : "");
                    db.insertWithOnConflict(InfinityHubDbHelper.TABLE_PRODUCTS, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
            promise.resolve(products.size());
        } catch (Exception e) {
            promise.reject("SQLITE_UPSERT_ERR", e.getMessage(), e);
        }
    }

    @ReactMethod
    public void getCachedProducts(String tenantId, Promise promise) {
        try {
            SQLiteDatabase db = dbHelper.getReadableDatabase();
            WritableArray result = Arguments.createArray();
            try (Cursor c = db.rawQuery(
                    "SELECT payload_json, stock_quantity FROM " + InfinityHubDbHelper.TABLE_PRODUCTS +
                            " WHERE tenant_id = ? ORDER BY name ASC",
                    new String[]{tenantId})) {
                while (c.moveToNext()) {
                    WritableMap row = Arguments.createMap();
                    row.putString("payloadJson", c.getString(0));
                    row.putInt("stockQuantity", c.getInt(1));
                    result.pushMap(row);
                }
            }
            promise.resolve(result);
        } catch (Exception e) {
            promise.reject("SQLITE_QUERY_ERR", e.getMessage(), e);
        }
    }

    @ReactMethod
    public void findProductByBarcode(String tenantId, String barcode, Promise promise) {
        try {
            SQLiteDatabase db = dbHelper.getReadableDatabase();
            try (Cursor c = db.rawQuery(
                    "SELECT payload_json, stock_quantity FROM " + InfinityHubDbHelper.TABLE_PRODUCTS +
                            " WHERE tenant_id = ? AND (barcode = ? OR sku = ?) LIMIT 1",
                    new String[]{tenantId, barcode, barcode})) {
                if (c.moveToFirst()) {
                    WritableMap row = Arguments.createMap();
                    row.putString("payloadJson", c.getString(0));
                    row.putInt("stockQuantity", c.getInt(1));
                    promise.resolve(row);
                } else {
                    promise.resolve(null);
                }
            }
        } catch (Exception e) {
            promise.reject("SQLITE_BARCODE_ERR", e.getMessage(), e);
        }
    }

    @ReactMethod
    public void decrementLocalStock(String tenantId, String productId, int quantity, Promise promise) {
        try {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            db.execSQL(
                    "UPDATE " + InfinityHubDbHelper.TABLE_PRODUCTS +
                            " SET stock_quantity = MAX(0, stock_quantity - ?) WHERE tenant_id = ? AND id = ?",
                    new Object[]{quantity, tenantId, productId}
            );
            promise.resolve(true);
        } catch (Exception e) {
            promise.reject("SQLITE_STOCK_ERR", e.getMessage(), e);
        }
    }

    @ReactMethod
    public void enqueueOfflineBill(
            String clientUuid,
            String tenantId,
            String payloadJson,
            String signatureHash,
            String createdAt,
            Promise promise) {
        try {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            ContentValues cv = new ContentValues();
            cv.put("client_uuid", clientUuid);
            cv.put("tenant_id", tenantId);
            cv.put("payload_json", payloadJson);
            cv.put("status", "PENDING_SYNC");
            cv.put("signature_hash", signatureHash);
            cv.put("retry_count", 0);
            cv.put("created_at", createdAt);
            db.insertWithOnConflict(InfinityHubDbHelper.TABLE_OFFLINE_BILLS, null, cv, SQLiteDatabase.CONFLICT_IGNORE);
            promise.resolve(clientUuid);
        } catch (Exception e) {
            promise.reject("SQLITE_QUEUE_ERR", e.getMessage(), e);
        }
    }

    @ReactMethod
    public void getPendingBills(String tenantId, Promise promise) {
        try {
            SQLiteDatabase db = dbHelper.getReadableDatabase();
            WritableArray arr = Arguments.createArray();
            try (Cursor c = db.rawQuery(
                    "SELECT client_uuid, tenant_id, payload_json, status, signature_hash, retry_count, created_at " +
                            "FROM " + InfinityHubDbHelper.TABLE_OFFLINE_BILLS +
                            " WHERE tenant_id = ? AND status IN ('PENDING_SYNC', 'FAILED') ORDER BY created_at ASC",
                    new String[]{tenantId})) {
                while (c.moveToNext()) {
                    WritableMap row = Arguments.createMap();
                    row.putString("clientUuid", c.getString(0));
                    row.putString("tenantId", c.getString(1));
                    row.putString("payloadJson", c.getString(2));
                    row.putString("status", c.getString(3));
                    row.putString("signatureHash", c.getString(4));
                    row.putInt("retryCount", c.getInt(5));
                    row.putString("createdAt", c.getString(6));
                    arr.pushMap(row);
                }
            }
            promise.resolve(arr);
        } catch (Exception e) {
            promise.reject("SQLITE_PENDING_ERR", e.getMessage(), e);
        }
    }

    @ReactMethod
    public void markBillSynced(String clientUuid, Promise promise) {
        try {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            ContentValues cv = new ContentValues();
            cv.put("status", "SYNCED");
            cv.put("error_message", (String) null);
            db.update(InfinityHubDbHelper.TABLE_OFFLINE_BILLS, cv, "client_uuid = ?", new String[]{clientUuid});
            promise.resolve(true);
        } catch (Exception e) {
            promise.reject("SQLITE_SYNC_ERR", e.getMessage(), e);
        }
    }

    @ReactMethod
    public void markBillFailed(String clientUuid, String errorMessage, Promise promise) {
        try {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            db.execSQL(
                    "UPDATE " + InfinityHubDbHelper.TABLE_OFFLINE_BILLS +
                            " SET status = 'FAILED', retry_count = retry_count + 1, error_message = ? WHERE client_uuid = ?",
                    new Object[]{errorMessage, clientUuid}
            );
            promise.resolve(true);
        } catch (Exception e) {
            promise.reject("SQLITE_FAIL_ERR", e.getMessage(), e);
        }
    }
}
