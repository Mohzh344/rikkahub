package me.rerere.rikkahub.data.db.migrations

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import me.rerere.rikkahub.data.db.DatabaseMigrationTracker

private const val TAG = "Migration_35_36"

/**
 * sub_agent_task 加上 token 用量：输入、输出、缓存，以及「提供方到底有没有返回用量」。
 *
 * 老数据都是 0，`usage_reported` 是 0 表示没记录过，界面显示「不可用」而不是「0 token」。
 * 只加列，不动已有的行。
 */
val Migration_35_36 = object : Migration(35, 36) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Log.i(TAG, "migrate: start migrate from 35 to 36 (sub agent task tokens)")
        DatabaseMigrationTracker.onMigrationStart(35, 36)
        try {
            db.execSQL("ALTER TABLE `sub_agent_task` ADD COLUMN `prompt_tokens` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `sub_agent_task` ADD COLUMN `completion_tokens` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `sub_agent_task` ADD COLUMN `cached_tokens` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `sub_agent_task` ADD COLUMN `usage_reported` INTEGER NOT NULL DEFAULT 0")
            Log.i(TAG, "migrate: migrate from 35 to 36 success")
        } finally {
            DatabaseMigrationTracker.onMigrationEnd()
        }
    }
}
