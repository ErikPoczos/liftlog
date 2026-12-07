package app.liftlog.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val NumberWidth = 28.dp
private val WeightWidth = 68.dp
private val RepsWidth = 52.dp
private val CheckWidth = 48.dp

/** Column titles above the set rows. */
@Composable
fun SetHeader(showPrevious: Boolean = true) {
    val style = MaterialTheme.typography.labelMedium
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Set", style = style, color = color, modifier = Modifier.width(NumberWidth), textAlign = TextAlign.Center)
        Text(if (showPrevious) "Previous" else "", style = style, color = color, modifier = Modifier.weight(1f))
        Text("kg", style = style, color = color, modifier = Modifier.width(WeightWidth), textAlign = TextAlign.Center)
        Text("Reps", style = style, color = color, modifier = Modifier.width(RepsWidth), textAlign = TextAlign.Center)
        Box(Modifier.width(CheckWidth))
    }
}

/**
 * One editable set: number, previous value, weight, reps and done checkbox (SPEC 3.3, 3.6).
 * Swipe the row to the left to delete it. Errors are shown under the row.
 */
@Composable
fun SetRow(
    number: Int,
    weightText: String,
    repsText: String,
    weightError: String?,
    repsError: String?,
    isDone: Boolean,
    canTick: Boolean,
    previous: String?,
    isPr: Boolean,
    onWeightChange: (String) -> Unit,
    onRepsChange: (String) -> Unit,
    onDoneChange: (Boolean) -> Unit,
    onPreviousClick: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    val swipe = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = swipe,
        enableDismissFromStartToEnd = false,
        onDismiss = { onDelete() },
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
        modifier = Modifier.semantics {
            customActions = listOf(CustomAccessibilityAction("Delete set $number") { onDelete(); true })
        },
    ) {
        SetRowContent(
            number, weightText, repsText, weightError, repsError, isDone, canTick, previous, isPr,
            onWeightChange, onRepsChange, onDoneChange, onPreviousClick,
        )
    }
}

@Composable
private fun SetRowContent(
    number: Int,
    weightText: String,
    repsText: String,
    weightError: String?,
    repsError: String?,
    isDone: Boolean,
    canTick: Boolean,
    previous: String?,
    isPr: Boolean,
    onWeightChange: (String) -> Unit,
    onRepsChange: (String) -> Unit,
    onDoneChange: (Boolean) -> Unit,
    onPreviousClick: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val background = if (isDone) colors.secondaryContainer else colors.surfaceContainerLow
    Column(
        Modifier
            .fillMaxWidth()
            .background(background, RoundedCornerShape(8.dp))
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(NumberWidth), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$number", style = MaterialTheme.typography.titleSmall)
                    if (isPr) PrBadge(small = true)
                }
            }
            Previous(previous, onPreviousClick, Modifier.weight(1f))
            NumberField(
                value = weightText,
                onValueChange = onWeightChange,
                isError = weightError != null,
                keyboardType = KeyboardType.Decimal,
                description = "Weight, set $number",
                width = WeightWidth,
            )
            NumberField(
                value = repsText,
                onValueChange = onRepsChange,
                isError = repsError != null,
                keyboardType = KeyboardType.Number,
                description = "Reps, set $number",
                width = RepsWidth,
            )
            Checkbox(
                checked = isDone,
                onCheckedChange = onDoneChange,
                enabled = canTick,
                modifier = Modifier.width(CheckWidth).semantics { contentDescription = "Done, set $number" },
            )
        }
        val error = listOfNotNull(weightError?.let { "Weight: $it" }, repsError?.let { "Reps: $it" })
        if (error.isNotEmpty()) {
            Text(
                text = error.joinToString("  ·  "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = NumberWidth + 4.dp, bottom = 2.dp),
            )
        }
    }
}

@Composable
private fun Previous(previous: String?, onClick: (() -> Unit)?, modifier: Modifier) {
    val text = previous ?: "–"
    Box(modifier) {
        if (previous != null && onClick != null) {
            TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text(text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    isError: Boolean,
    keyboardType: KeyboardType,
    description: String,
    width: Dp,
) {
    val colors = MaterialTheme.colorScheme
    val borderColor = if (isError) colors.error else colors.outline
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            textAlign = TextAlign.Center,
            color = if (isError) colors.error else LocalContentColor.current,
        ),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next),
        modifier = Modifier
            .width(width)
            .height(40.dp)
            .semantics { contentDescription = description },
        decorationBox = { inner ->
            Box(
                Modifier
                    .border(if (isError) 2.dp else 1.dp, borderColor, RoundedCornerShape(8.dp))
                    .background(colors.surface, RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) { inner() }
        },
    )
}

/** Trophy badge for a PR set (SPEC 5.1). */
@Composable
fun PrBadge(modifier: Modifier = Modifier, small: Boolean = false) {
    Text(
        text = "🏆",
        style = if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium,
        modifier = modifier.semantics { contentDescription = "Personal record" },
    )
}
