package saakshi.rider.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val Pad = PaddingValues(horizontal = 16.dp, vertical = 8.dp)

/** The main action on a screen: an orange block. */
@Composable
fun Cta(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val t = tokens
    Button(
        onClick,
        modifier,
        enabled = enabled,
        shape = Round,
        colors = ButtonDefaults.buttonColors(
            containerColor = Light.orange,
            contentColor = Color.White,
            disabledContainerColor = t.soft,
            disabledContentColor = t.muted,
        ),
        contentPadding = Pad,
        content = content,
    )
}

/** A secondary action: one ruled box with an ink label. */
@Composable
fun Ghost(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val t = tokens
    OutlinedButton(
        onClick,
        modifier,
        enabled = enabled,
        shape = Round,
        border = BorderStroke(1.dp, if (enabled) t.rule else t.hairline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = t.contrast, disabledContentColor = t.muted),
        contentPadding = Pad,
        content = content,
    )
}

/** A text action: blue, no underline. */
@Composable
fun Link(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    TextButton(onClick, modifier, enabled = enabled, shape = Round, content = content)
}

/** A page title: bold, with an orange bar hanging in the left margin. */
@Composable
fun Title(text: String, modifier: Modifier = Modifier) {
    val bar = tokens.orange
    Text(
        text,
        modifier.drawBehind {
            drawRect(bar, Offset(-12.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
        },
        color = tokens.contrast,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A line of periods between sections, as in a text file. */
@Composable
fun Dots(modifier: Modifier = Modifier) {
    Text(
        ".".repeat(160),
        modifier.clearAndSetSemantics {},
        color = tokens.hairline,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
    )
}

/** One fact per block, behind a marker. Used for DEMO. */
@Composable
fun Mark(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.background(tokens.highlight, Badge).padding(horizontal = 4.dp),
        color = Color.Black,
        fontWeight = FontWeight.Bold,
    )
}

private val Inner = RoundedCornerShape(14.dp)

/** A box outlined once in the text colour. With [double], an inner second frame marks a total. */
@Composable
fun Frame(
    modifier: Modifier = Modifier,
    double: Boolean = false,
    color: Color = tokens.rule,
    fill: Color = Color.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    val outer = modifier.border(1.dp, color, Card)
    val inner = if (double) Modifier.padding(4.dp).border(1.dp, color, Inner) else Modifier
    val shape = if (double) Inner else Card
    Column(outer.then(inner).clip(shape).background(fill.takeOrElse { MaterialTheme.colorScheme.surface }).padding(16.dp), content = content)
}
