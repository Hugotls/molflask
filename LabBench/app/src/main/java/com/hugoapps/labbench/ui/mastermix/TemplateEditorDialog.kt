package com.hugoapps.labbench.ui.mastermix

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hugoapps.labbench.R
import com.hugoapps.labbench.domain.mastermix.MixComponent
import com.hugoapps.labbench.domain.mastermix.MixTemplate
import com.hugoapps.labbench.domain.mastermix.VolumeSpec
import com.hugoapps.labbench.domain.units.Concentration
import com.hugoapps.labbench.domain.units.ConcentrationUnit
import com.hugoapps.labbench.domain.units.NumberParser
import com.hugoapps.labbench.domain.units.ParseResult
import com.hugoapps.labbench.ui.components.ErrorBanner
import com.hugoapps.labbench.ui.components.UnitDropdownButton

private data class EditableComponent(
    val id: Long,
    val name: String,
    val isFixed: Boolean,
    val fixedUlText: String,
    val stockText: String,
    val stockUnit: ConcentrationUnit,
    val finalText: String,
    val finalUnit: ConcentrationUnit,
    val dilutable: Boolean,
    val addedPerWell: Boolean
)

private val EditableComponentsSaver = listSaver<SnapshotStateList<EditableComponent>, Any>(
    save = { list ->
        buildList {
            list.forEach { c ->
                add(c.id)
                add(c.name)
                add(c.isFixed)
                add(c.fixedUlText)
                add(c.stockText)
                add(c.stockUnit.name)
                add(c.finalText)
                add(c.finalUnit.name)
                add(c.dilutable)
                add(c.addedPerWell)
            }
        }
    },
    restore = { flat ->
        mutableStateListOf<EditableComponent>().apply {
            var i = 0
            while (i + 9 < flat.size) {
                val stockUnit = ConcentrationUnit.entries.firstOrNull { it.name == flat[i + 5] as String }
                    ?: ConcentrationUnit.UM
                val finalUnit = ConcentrationUnit.entries.firstOrNull { it.name == flat[i + 7] as String }
                    ?: ConcentrationUnit.UM
                add(
                    EditableComponent(
                        id = flat[i] as Long,
                        name = flat[i + 1] as String,
                        isFixed = flat[i + 2] as Boolean,
                        fixedUlText = flat[i + 3] as String,
                        stockText = flat[i + 4] as String,
                        stockUnit = stockUnit,
                        finalText = flat[i + 6] as String,
                        finalUnit = finalUnit,
                        dilutable = flat[i + 8] as Boolean,
                        addedPerWell = flat[i + 9] as Boolean
                    )
                )
                i += 10
            }
        }
    }
)

@Composable
fun TemplateEditorDialog(
    initialTemplate: MixTemplate?,
    onDismiss: () -> Unit,
    onSave: (MixTemplate) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initialTemplate?.name ?: "Custom PCR Mix") }
    var rxnVolumeText by rememberSaveable {
        mutableStateOf(initialTemplate?.reactionVolumeUl?.toString() ?: "25")
    }
    var nextId by rememberSaveable { mutableStateOf(100L) }
    val components = rememberSaveable(saver = EditableComponentsSaver) {
        mutableStateListOf<EditableComponent>().apply {
            val source = initialTemplate?.components ?: listOf(
                MixComponent(
                    name = "10X Buffer",
                    volume = VolumeSpec.FromConcentration(
                        Concentration(10.0, ConcentrationUnit.X),
                        Concentration(1.0, ConcentrationUnit.X)
                    )
                ),
                MixComponent(
                    name = "Polymerase",
                    volume = VolumeSpec.Fixed(0.25),
                    dilutable = false
                ),
                MixComponent(
                    name = "Template DNA",
                    volume = VolumeSpec.Fixed(1.0),
                    addedPerWell = true
                )
            )
            source.forEachIndexed { idx, comp ->
                when (val spec = comp.volume) {
                    is VolumeSpec.Fixed -> add(
                        EditableComponent(
                            id = idx.toLong(),
                            name = comp.name,
                            isFixed = true,
                            fixedUlText = spec.perReactionUl.toString(),
                            stockText = "10",
                            stockUnit = ConcentrationUnit.UM,
                            finalText = "0.5",
                            finalUnit = ConcentrationUnit.UM,
                            dilutable = comp.dilutable,
                            addedPerWell = comp.addedPerWell
                        )
                    )
                    is VolumeSpec.FromConcentration -> add(
                        EditableComponent(
                            id = idx.toLong(),
                            name = comp.name,
                            isFixed = false,
                            fixedUlText = "1",
                            stockText = spec.stock.value.toString(),
                            stockUnit = spec.stock.unit,
                            finalText = spec.final.value.toString(),
                            finalUnit = spec.final.unit,
                            dilutable = comp.dilutable,
                            addedPerWell = comp.addedPerWell
                        )
                    )
                }
            }
        }
    }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initialTemplate == null) "New Mix Template" else "Edit Mix Template")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                validationError?.let { err ->
                    ErrorBanner(message = err)
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Template Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = rxnVolumeText,
                    onValueChange = { rxnVolumeText = it },
                    label = { Text("Reaction Volume (µL)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Components (Water is calculated automatically)",
                    style = MaterialTheme.typography.titleSmall
                )

                components.forEachIndexed { index, item ->
                    ComponentEditorCard(
                        item = item,
                        canDelete = components.size > 1,
                        onUpdate = { updated -> components[index] = updated },
                        onDelete = { components.removeAt(index) }
                    )
                }

                OutlinedButton(
                    onClick = {
                        nextId += 1
                        components.add(
                            EditableComponent(
                                id = nextId,
                                name = "Reagent ${components.size + 1}",
                                isFixed = false,
                                fixedUlText = "1",
                                stockText = "10",
                                stockUnit = ConcentrationUnit.UM,
                                finalText = "0.5",
                                finalUnit = ConcentrationUnit.UM,
                                dilutable = true,
                                addedPerWell = false
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Add Component")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isEmpty()) {
                        validationError = "Template name cannot be empty."
                        return@Button
                    }
                    val rxnVolRes = NumberParser.parsePositiveDouble(rxnVolumeText, "Reaction volume")
                    if (rxnVolRes !is ParseResult.Success) {
                        validationError = (rxnVolRes as ParseResult.Error).message
                        return@Button
                    }
                    val builtComponents = mutableListOf<MixComponent>()
                    for ((i, c) in components.withIndex()) {
                        val compName = c.name.trim().ifEmpty { "Reagent ${i + 1}" }
                        val spec: VolumeSpec = if (c.isFixed) {
                            val v = NumberParser.parseNonNegativeDouble(c.fixedUlText, "$compName volume")
                            if (v !is ParseResult.Success) {
                                validationError = (v as ParseResult.Error).message
                                return@Button
                            }
                            VolumeSpec.Fixed(v.value)
                        } else {
                            val s = NumberParser.parsePositiveDouble(c.stockText, "$compName stock")
                            if (s !is ParseResult.Success) {
                                validationError = (s as ParseResult.Error).message
                                return@Button
                            }
                            val f = NumberParser.parsePositiveDouble(c.finalText, "$compName final")
                            if (f !is ParseResult.Success) {
                                validationError = (f as ParseResult.Error).message
                                return@Button
                            }
                            VolumeSpec.FromConcentration(
                                stock = Concentration(s.value, c.stockUnit),
                                final = Concentration(f.value, c.finalUnit)
                            )
                        }
                        builtComponents.add(
                            MixComponent(
                                name = compName,
                                volume = spec,
                                dilutable = c.dilutable,
                                addedPerWell = c.addedPerWell
                            )
                        )
                    }
                    onSave(
                        MixTemplate(
                            name = cleanName,
                            reactionVolumeUl = rxnVolRes.value,
                            components = builtComponents
                        )
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ComponentEditorCard(
    item: EditableComponent,
    canDelete: Boolean,
    onUpdate: (EditableComponent) -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = item.name,
                    onValueChange = { onUpdate(item.copy(name = it)) },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                if (canDelete) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = "Delete component"
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !item.isFixed,
                    onClick = { onUpdate(item.copy(isFixed = false)) },
                    label = { Text("Stock → Final") }
                )
                FilterChip(
                    selected = item.isFixed,
                    onClick = { onUpdate(item.copy(isFixed = true)) },
                    label = { Text("Fixed µL") }
                )
            }

            if (item.isFixed) {
                OutlinedTextField(
                    value = item.fixedUlText,
                    onValueChange = { onUpdate(item.copy(fixedUlText = it)) },
                    label = { Text("Volume per rxn (µL)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = item.stockText,
                        onValueChange = { onUpdate(item.copy(stockText = it)) },
                        label = { Text("Stock") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    UnitDropdownButton(
                        selected = item.stockUnit,
                        options = ConcentrationUnit.entries,
                        optionLabel = { it.symbol },
                        onSelected = { onUpdate(item.copy(stockUnit = it)) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = item.finalText,
                        onValueChange = { onUpdate(item.copy(finalText = it)) },
                        label = { Text("Final") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    UnitDropdownButton(
                        selected = item.finalUnit,
                        options = ConcentrationUnit.entries,
                        optionLabel = { it.symbol },
                        onSelected = { onUpdate(item.copy(finalUnit = it)) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Dilutable (OFF for enzymes)", style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = item.dilutable,
                    onCheckedChange = { onUpdate(item.copy(dilutable = it)) }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Added per well (template)", style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = item.addedPerWell,
                    onCheckedChange = { onUpdate(item.copy(addedPerWell = it)) }
                )
            }
        }
    }
}
