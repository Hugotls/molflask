package com.hugoapps.labbench.data

import android.content.ContentValues
import com.hugoapps.labbench.domain.mastermix.MixComponent
import com.hugoapps.labbench.domain.mastermix.MixTemplate
import com.hugoapps.labbench.domain.mastermix.VolumeSpec
import com.hugoapps.labbench.domain.units.Concentration
import com.hugoapps.labbench.domain.units.ConcentrationUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class StoredMixTemplate(
    val id: Long,
    val template: MixTemplate,
    val isBuiltIn: Boolean
)

class MixTemplateRepository(private val database: LabBenchDatabase) {

    private val _templates = MutableStateFlow<List<StoredMixTemplate>>(emptyList())
    val templates: StateFlow<List<StoredMixTemplate>> = _templates.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        _templates.value = queryAll()
    }

    fun createTemplate(template: MixTemplate): Long {
        val db = database.writableDatabase
        db.beginTransaction()
        return try {
            val id = LabBenchDatabase.insertTemplateInternal(
                db = db,
                template = template,
                isBuiltIn = false,
                createdAt = System.currentTimeMillis()
            )
            db.setTransactionSuccessful()
            id
        } finally {
            db.endTransaction()
            refresh()
        }
    }

    fun updateTemplate(id: Long, template: MixTemplate) {
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            val tv = ContentValues().apply {
                put("name", template.name)
                put("reaction_volume_ul", template.reactionVolumeUl)
            }
            db.update("mix_templates", tv, "id = ?", arrayOf(id.toString()))
            db.delete("mix_components", "template_id = ?", arrayOf(id.toString()))
            LabBenchDatabase.insertComponentsInternal(db, id, template)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
            refresh()
        }
    }

    fun duplicateTemplate(source: StoredMixTemplate): Long {
        val copy = source.template.copy(name = "${source.template.name} (Copy)")
        return createTemplate(copy)
    }

    fun deleteTemplate(id: Long) {
        val db = database.writableDatabase
        db.delete("mix_templates", "id = ?", arrayOf(id.toString()))
        refresh()
    }

    private fun queryAll(): List<StoredMixTemplate> {
        val db = database.readableDatabase
        val result = mutableListOf<StoredMixTemplate>()
        db.rawQuery(
            "SELECT id, name, reaction_volume_ul, is_built_in FROM mix_templates ORDER BY id ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val name = cursor.getString(1)
                val rxnVol = cursor.getDouble(2)
                val isBuiltIn = cursor.getInt(3) == 1
                val components = queryComponents(db, id)
                result.add(
                    StoredMixTemplate(
                        id = id,
                        template = MixTemplate(
                            name = name,
                            reactionVolumeUl = rxnVol,
                            components = components
                        ),
                        isBuiltIn = isBuiltIn
                    )
                )
            }
        }
        return result
    }

    private fun queryComponents(db: android.database.sqlite.SQLiteDatabase, templateId: Long): List<MixComponent> {
        val list = mutableListOf<MixComponent>()
        db.rawQuery(
            """
            SELECT name, spec_type, per_reaction_ul, stock_val, stock_unit, final_val, final_unit, mw, dilutable, added_per_well
            FROM mix_components
            WHERE template_id = ?
            ORDER BY position ASC
            """.trimIndent(),
            arrayOf(templateId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0)
                val specType = c.getString(1)
                val dilutable = c.getInt(8) == 1
                val addedPerWell = c.getInt(9) == 1

                val spec: VolumeSpec = if (specType == "FIXED") {
                    VolumeSpec.Fixed(c.getDouble(2))
                } else {
                    val stockUnit = ConcentrationUnit.entries.firstOrNull { it.name == c.getString(4) }
                        ?: ConcentrationUnit.UM
                    val finalUnit = ConcentrationUnit.entries.firstOrNull { it.name == c.getString(6) }
                        ?: ConcentrationUnit.UM
                    val mw = if (c.isNull(7)) null else c.getDouble(7)
                    VolumeSpec.FromConcentration(
                        stock = Concentration(c.getDouble(3), stockUnit),
                        final = Concentration(c.getDouble(5), finalUnit),
                        molecularWeightGPerMol = mw
                    )
                }
                list.add(
                    MixComponent(
                        name = name,
                        volume = spec,
                        dilutable = dilutable,
                        addedPerWell = addedPerWell
                    )
                )
            }
        }
        return list
    }
}
