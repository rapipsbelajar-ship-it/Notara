package com.notara.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.notara.app.data.Avatar
import com.notara.app.data.PlantMath
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Gambar profil bawaan: enam tanaman herbarium saat mekar, dan dua yang masih tunas. */
private class Pot(val species: Int, val growth: Float, val stage: Int, val name: String)
private val Pots = PlantMath.SpeciesNames.mapIndexed { i, n -> Pot(i, 1f, PlantMath.Stages.size - 1, n) } + listOf(Pot(0, 0.12f, 2, "Tunas"), Pot(1, 0.3f, 3, "Kaktus kecil"))
val AvatarNames: List<String> = Pots.map { it.name }

/** Bulat, bergaris tipis. Tanpa keterangan suara; pemanggilnya yang memberi label. */
@Composable
fun AvatarView(avatar: Avatar, size: Dp, modifier: Modifier = Modifier) {
    val c = Nt.colors
    Box(modifier.size(size).clip(CircleShape).background(c.fill).border(1.dp, c.separator, CircleShape).clearAndSetSemantics { }, contentAlignment = Alignment.BottomCenter) {
        when (avatar) {
            is Avatar.Plant -> {
                val pot = Pots[avatar.index.mod(Pots.size)]
                PlantCanvas(pot.species, pot.growth, pot.stage, 0, Modifier.padding(top = size * 0.08f).size(size * 0.86f, size * 0.92f).clipToBounds(), animated = false)
            }
            is Avatar.Photo -> {
                val image by produceState<ImageBitmap?>(null, avatar) { value = withContext(Dispatchers.Default) { avatar.bitmap()?.asImageBitmap() } }
                image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
    }
}

/** Baris pilihan gambar profil: dari galeri, lalu tanaman bawaan. */
@Composable
fun AvatarChoices(selected: Avatar, onPick: (Avatar) -> Unit, onGallery: () -> Unit, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    Row(modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.page, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(60.dp).clip(CircleShape).background(if (selected is Avatar.Photo) c.accentFill else c.fill).bounceClick { haptics.tick(); onGallery() }
                .clearAndSetSemantics { contentDescription = "Pakai foto dari galeri"; role = androidx.compose.ui.semantics.Role.Button; onClick { onGallery(); true } },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.AddPhotoAlternate, null, tint = if (selected is Avatar.Photo) c.onAccent else c.secondaryLabel) }
        AvatarNames.forEachIndexed { i, name ->
            val on = selected == Avatar.Plant(i)
            Box(
                Modifier.size(60.dp).border(2.dp, if (on) c.accent else androidx.compose.ui.graphics.Color.Transparent, CircleShape).padding(4.dp).clip(CircleShape).bounceClick { haptics.tick(); onPick(Avatar.Plant(i)) }
                    .clearAndSetSemantics { contentDescription = "Gambar profil $name"; this.selected = on; role = androidx.compose.ui.semantics.Role.RadioButton; onClick { onPick(Avatar.Plant(i)); true } }
            ) { AvatarView(Avatar.Plant(i), 52.dp) }
        }
    }
}
