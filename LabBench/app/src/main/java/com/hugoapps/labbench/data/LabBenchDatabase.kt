package com.hugoapps.labbench.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.hugoapps.labbench.domain.mastermix.MixPresets
import com.hugoapps.labbench.domain.mastermix.MixTemplate
import com.hugoapps.labbench.domain.mastermix.VolumeSpec
import com.hugoapps.labbench.domain.timers.TimerStep

class LabBenchDatabase(context: Context) : SQLiteOpenHelper(
    context,
    DB_NAME,
    null,
    DB_VERSION
) {
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE mix_templates (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                reaction_volume_ul REAL NOT NULL,
                is_built_in INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE mix_components (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                template_id INTEGER NOT NULL,
                position INTEGER NOT NULL,
                name TEXT NOT NULL,
                spec_type TEXT NOT NULL,
                per_reaction_ul REAL,
                stock_val REAL,
                stock_unit TEXT,
                final_val REAL,
                final_unit TEXT,
                mw REAL,
                dilutable INTEGER NOT NULL DEFAULT 1,
                added_per_well INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(template_id) REFERENCES mix_templates(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE timer_sequences (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                auto_advance INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE timer_steps (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                sequence_id INTEGER NOT NULL,
                position INTEGER NOT NULL,
                label TEXT NOT NULL,
                duration_ms INTEGER NOT NULL,
                pre_alert_ms INTEGER,
                FOREIGN KEY(sequence_id) REFERENCES timer_sequences(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE active_timers (
                instance_id INTEGER PRIMARY KEY AUTOINCREMENT,
                sequence_id INTEGER NOT NULL,
                sequence_name TEXT NOT NULL,
                auto_advance INTEGER NOT NULL,
                steps_json TEXT NOT NULL,
                state_type TEXT NOT NULL,
                step_index INTEGER NOT NULL,
                ends_at_epoch_ms INTEGER NOT NULL,
                remaining_ms INTEGER NOT NULL,
                pre_alert_fired INTEGER NOT NULL DEFAULT 0,
                anchor_elapsed_ms INTEGER,
                anchor_boot_count INTEGER
            )
            """.trimIndent()
        )

        seedBuiltInMixTemplates(db)
        seedDefaultTimerSequences(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE active_timers ADD COLUMN anchor_elapsed_ms INTEGER")
            db.execSQL("ALTER TABLE active_timers ADD COLUMN anchor_boot_count INTEGER")
        }
    }

    private fun seedBuiltInMixTemplates(db: SQLiteDatabase) {
        val now = System.currentTimeMillis()
        for (preset in MixPresets.ALL) {
            insertTemplateInternal(db, preset, isBuiltIn = true, createdAt = now)
        }
    }

    private fun seedDefaultTimerSequences(db: SQLiteDatabase) {
        insertSequenceInternal(
            db = db,
            name = "PCR Cleanup (Spin Column)",
            autoAdvance = false,
            steps = listOf(
                TimerStep(label = "Bind DNA (spin)", durationMs = 60_000L),
                TimerStep(label = "PE Wash + spin", durationMs = 60_000L),
                TimerStep(label = "Dry column spin", durationMs = 120_000L),
                TimerStep(label = "Elution incubation", durationMs = 120_000L)
            )
        )
        insertSequenceInternal(
            db = db,
            name = "Agarose Gel Run (45 min)",
            autoAdvance = false,
            steps = listOf(
                TimerStep(label = "Electrophoresis 100V", durationMs = 45 * 60_000L, preAlertMs = 5 * 60_000L),
                TimerStep(label = "Gel stain / destain", durationMs = 15 * 60_000L)
            )
        )
    }

    companion object {
        private const val DB_NAME = "labbench.db"
        private const val DB_VERSION = 2

        fun insertTemplateInternal(
            db: SQLiteDatabase,
            template: MixTemplate,
            isBuiltIn: Boolean,
            createdAt: Long
        ): Long {
            val tv = ContentValues().apply {
                put("name", template.name)
                put("reaction_volume_ul", template.reactionVolumeUl)
                put("is_built_in", if (isBuiltIn) 1 else 0)
                put("created_at", createdAt)
            }
            val templateId = db.insert("mix_templates", null, tv)
            insertComponentsInternal(db, templateId, template)
            return templateId
        }

        fun insertComponentsInternal(
            db: SQLiteDatabase,
            templateId: Long,
            template: MixTemplate
        ) {
            template.components.forEachIndexed { idx, comp ->
                val cv = ContentValues().apply {
                    put("template_id", templateId)
                    put("position", idx)
                    put("name", comp.name)
                    put("dilutable", if (comp.dilutable) 1 else 0)
                    put("added_per_well", if (comp.addedPerWell) 1 else 0)
                    when (val spec = comp.volume) {
                        is VolumeSpec.Fixed -> {
                            put("spec_type", "FIXED")
                            put("per_reaction_ul", spec.perReactionUl)
                        }
                        is VolumeSpec.FromConcentration -> {
                            put("spec_type", "CONC")
                            put("stock_val", spec.stock.value)
                            put("stock_unit", spec.stock.unit.name)
                            put("final_val", spec.final.value)
                            put("final_unit", spec.final.unit.name)
                            if (spec.molecularWeightGPerMol != null) {
                                put("mw", spec.molecularWeightGPerMol)
                            }
                        }
                    }
                }
                db.insert("mix_components", null, cv)
            }
        }

        fun insertSequenceInternal(
            db: SQLiteDatabase,
            name: String,
            autoAdvance: Boolean,
            steps: List<TimerStep>
        ): Long {
            val sv = ContentValues().apply {
                put("name", name)
                put("auto_advance", if (autoAdvance) 1 else 0)
            }
            val seqId = db.insert("timer_sequences", null, sv)
            steps.forEachIndexed { idx, step ->
                val stepCv = ContentValues().apply {
                    put("sequence_id", seqId)
                    put("position", idx)
                    put("label", step.label)
                    put("duration_ms", step.durationMs)
                    if (step.preAlertMs != null) {
                        put("pre_alert_ms", step.preAlertMs)
                    }
                }
                db.insert("timer_steps", null, stepCv)
            }
            return seqId
        }
    }
}
