package com.infinityhub.mobile;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * Local SQLite database helper for InfinityHub offline-first POS & inventory caching.
 */
public class InfinityHubDbHelper extends SQLiteOpenHelper {

    public static final String DATABASE_NAME = "infinityhub_offline.db";
    private static final int DATABASE_VERSION = 1;

    public static final String TABLE_PRODUCTS = "cached_products";
    public static final String TABLE_OFFLINE_BILLS = "offline_bills_queue";

    public InfinityHubDbHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS " + TABLE_PRODUCTS + " (" +
            "id TEXT NOT NULL, " +
            "tenant_id TEXT NOT NULL, " +
            "sku TEXT NOT NULL, " +
            "barcode TEXT NOT NULL, " +
            "name TEXT NOT NULL, " +
            "selling_price REAL NOT NULL DEFAULT 0, " +
            "tax_rate REAL NOT NULL DEFAULT 5, " +
            "stock_quantity INTEGER NOT NULL DEFAULT 0, " +
            "unit TEXT NOT NULL DEFAULT 'pcs', " +
            "category_id TEXT, " +
            "payload_json TEXT NOT NULL, " +
            "updated_at TEXT NOT NULL, " +
            "PRIMARY KEY (id, tenant_id))"
        );

        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_cached_products_barcode " +
            "ON " + TABLE_PRODUCTS + " (tenant_id, barcode)"
        );

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS " + TABLE_OFFLINE_BILLS + " (" +
            "client_uuid TEXT PRIMARY KEY, " +
            "tenant_id TEXT NOT NULL, " +
            "payload_json TEXT NOT NULL, " +
            "status TEXT NOT NULL DEFAULT 'PENDING_SYNC', " +
            "signature_hash TEXT, " +
            "retry_count INTEGER NOT NULL DEFAULT 0, " +
            "error_message TEXT, " +
            "created_at TEXT NOT NULL)"
        );

        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_offline_bills_status " +
            "ON " + TABLE_OFFLINE_BILLS + " (tenant_id, status, created_at)"
        );
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_PRODUCTS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_OFFLINE_BILLS);
        onCreate(db);
    }
}
