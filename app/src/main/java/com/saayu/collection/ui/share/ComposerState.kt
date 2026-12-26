package com.saayu.collection.ui.share

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.saayu.collection.data.ComposeData
import com.saayu.collection.domain.CardFields
import com.saayu.collection.domain.LogoChoice
import com.saayu.collection.domain.share.Audience
import com.saayu.collection.domain.share.ComposeKind
import com.saayu.collection.domain.share.Draft
import com.saayu.collection.domain.share.PriceVariant
import java.io.File

/** What is chosen and typed in one open composer. Typed words last as long as the composer does. */
class ComposerState(audience: Audience, variant: PriceVariant) {
    var audience by mutableStateOf(audience)
    var variant by mutableStateOf(variant)
    var editing by mutableStateOf(false)
    /** 0 is picking the pictures, 1 the preview and message. Only composers with a picker use 0. */
    var step by mutableIntStateOf(0)
    /** The logo of this share; off until switched on. */
    var logo by mutableStateOf(LogoChoice())
    /** Redraws after a remembered tick changed. */
    var ticksChanged by mutableIntStateOf(0)
    /** Raised when a button, not typing, changes the message, so the editor takes the new text. */
    var revision by mutableIntStateOf(0)
    private val drafts = mutableStateMapOf<String, Draft>()

    private val key get() = "${audience.key}/${variant.key}"
    var draft: Draft
        get() = drafts[key] ?: Draft()
        set(value) { drafts[key] = value }

    /** True while any typed message has not been copied or shared. */
    val unsent: Boolean get() = drafts.values.any { it.unsent }

    private fun saved(): ArrayList<String?> = ArrayList<String?>().also { out ->
        out.add(audience.key); out.add(variant.key); out.add(step.toString()); out.add(logo.toJson())
        drafts.forEach { (k, d) -> out.addAll(listOf(k, d.edit, d.base, d.sent)) }
    }

    companion object {
        /** So typed words are still there after a step to another screen and back. */
        val Saver: Saver<ComposerState, ArrayList<String?>> = Saver(
            save = { it.saved() },
            restore = { list ->
                val audience = Audience.entries.first { it.key == list[0] }
                ComposerState(audience, PriceVariant.of(list[1])).also { state ->
                    state.step = list[2]?.toInt() ?: 0
                    state.logo = LogoChoice.fromJson(list[3])
                    list.drop(4).chunked(4).forEach { d -> state.drafts[d[0]!!] = Draft(d[1], d[2], d[3]) }
                }
            },
        )
    }
}

@Composable
fun rememberComposerState(audience: Audience, variant: PriceVariant = PriceVariant.MESSAGE) =
    rememberSaveable(saver = ComposerState.Saver) { ComposerState(audience, variant) }

/** The pictures that go with a message. */
class ComposerImages(
    /** Changes whenever the chosen pictures or their layout change. */
    val key: Any,
    /** Draws or finds the files for the ticked labels into the given cache folder. Off the main thread. */
    val build: suspend (fields: CardFields, logo: LogoChoice, folder: String) -> List<File>,
    /** Whether "On the image" ticks are offered, and whether order details are among them. */
    val labels: Boolean = false,
    val orderLabels: Boolean = false,
    /** The words the ticked labels print, so they are checked like the message. */
    val labelStrings: (CardFields) -> List<String> = { emptyList() },
    /** A card with no label at all is not a card; a plain photo is fine. */
    val requireLabel: Boolean = true,
    val note: String = "",
    /** What the person should know before sending, such as a line without its photo. */
    val warning: String = "",
    /** Several files lose a typed caption in WhatsApp, so the text is pasted. */
    val count: Int = 0,
    /** The pictures the logo can go on; null when there is nothing to put it on. */
    val logo: LogoTargets? = null,
)

/** The first step of a two-step share: choosing what goes out. */
class ComposerPick(
    val title: String,
    /** On the Next button, such as "5 photos". */
    val chosen: String,
    /** Why Next is off, such as nothing ticked. */
    val blocker: String?,
    /** Fills the space between the title and Next, and does its own scrolling. */
    val content: @Composable ColumnScope.() -> Unit,
)

/** One composer: what it writes about, its pictures and where the main button sends it. */
class ComposerSpec(
    val kind: ComposeKind,
    val title: String,
    val to: String,
    /** Null while loading. */
    val data: ComposeData?,
    val audiences: List<Audience> = kind.audiences,
    val images: ComposerImages? = null,
    /** The main button, or null when copying is all there is to do. */
    val primary: String? = "Open WhatsApp",
    val onPrimary: (text: String, files: List<File>) -> Unit = { _, _ -> },
    /** Why nothing can be done yet, such as no color picked. */
    val blocker: String? = null,
    /** Videos are shared with their caption and no card preview. */
    val videoFiles: List<File>? = null,
    val variants: Boolean = false,
)
