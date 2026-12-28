package io.github.maltsoup.calcvault.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import io.github.maltsoup.calcvault.calc.CalculatorEngine
import io.github.maltsoup.calcvault.calc.EvalResult
import io.github.maltsoup.calcvault.vault.CalcHistoryEntry
import io.github.maltsoup.calcvault.vault.UnlockResult
import io.github.maltsoup.calcvault.vault.VaultCrypto
import io.github.maltsoup.calcvault.vault.VaultRepository
import kotlinx.coroutines.launch
import kotlin.math.ceil

/**
 * The calculator facade. Everything behaves like a regular scientific calculator, except that
 * pressing "=" on a bare 4–8 digit number is treated as a vault PIN attempt. A correct PIN
 * swaps this screen for the vault; short numbers (< 4 digits) still calculate normally.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorScreen(repo: VaultRepository, resetToken: Int = 0) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollState = rememberScrollState()

    var expression by rememberSaveable { mutableStateOf("") }
    var justEvaluated by rememberSaveable { mutableStateOf(false) }
    var sciExpanded by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var history by remember { mutableStateOf(repo.loadHistory()) }
    var showSetup by rememberSaveable { mutableStateOf(!repo.hasPin()) }
    var handledResetToken by rememberSaveable { mutableStateOf(resetToken) }

    // A new reset token (for example the "Calculator" vault shortcut) clears any previous
    // expression; rotation keeps the same token and keeps the input intact.
    LaunchedEffect(resetToken) {
        if (handledResetToken != resetToken) {
            handledResetToken = resetToken
            expression = ""
            justEvaluated = false
        }
    }

    val degrees = repo.angleDegrees

    fun haptic() {
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
    }

    fun notify(text: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(text, duration = SnackbarDuration.Short)
        }
    }

    fun commitResult() {
        val expr = expression
        if (expr.isEmpty()) return
        when (val result = CalculatorEngine.evaluate(expr, degrees)) {
            is EvalResult.Success -> {
                val formatted = CalculatorEngine.format(result.value)
                val entry = CalcHistoryEntry(pretty(expr), formatted)
                history = (listOf(entry) + history).take(MAX_HISTORY)
                repo.saveHistory(history)
                expression = formatted
                justEvaluated = true
            }
            is EvalResult.Failure -> notify(result.message)
        }
    }

    fun submit() {
        haptic()
        val expr = expression
        if (expr.isEmpty()) return

        // Disguised unlock: a freshly typed bare 4–8 digit number + "=" is checked as the vault PIN.
        // A computed 4-digit result followed by another "=" must never burn an attempt.
        if (!justEvaluated && CalculatorEngine.isRawDigits(expr) && repo.hasPin() &&
            expr.length in VaultCrypto.MIN_PIN_LENGTH..VaultCrypto.MAX_PIN_LENGTH
        ) {
            scope.launch {
                when (val result = repo.attemptUnlock(expr)) {
                    is UnlockResult.Success -> {
                        expression = ""
                        justEvaluated = false
                    }
                    is UnlockResult.WrongPin -> notify(
                        if (result.attemptsLeft > 0) {
                            "Incorrect PIN · ${result.attemptsLeft} attempt${if (result.attemptsLeft == 1) "" else "s"} left"
                        } else {
                            "Incorrect PIN"
                        }
                    )
                    is UnlockResult.LockedOut ->
                        notify("Too many attempts. Try again in ${seconds(result.millisRemaining)}s")
                    is UnlockResult.Cancelled -> Unit
                }
            }
            return
        }
        commitResult()
    }

    fun clearAll() {
        haptic()
        expression = ""
        justEvaluated = false
    }

    fun backspace() {
        haptic()
        if (justEvaluated) {
            expression = ""
            justEvaluated = false
            return
        }
        var text = expression
        if (text.isEmpty()) return
        val fn = FUNCTION_TOKENS.firstOrNull { text.endsWith(it) }
        text = if (fn != null) text.dropLast(fn.length) else text.dropLast(1)
        expression = text
    }

    fun smartParen() {
        haptic()
        var text = expression
        if (justEvaluated) {
            justEvaluated = false
            text = ""
        }
        val (open, close) = parenCounts(text)
        val next = if (open > close && text.isNotEmpty() && text.last() !in "+-*/^(") {
            "$text)"
        } else {
            "$text("
        }
        if (next.length <= CalculatorEngine.MAX_INPUT_LENGTH) expression = next
    }

    fun input(token: String) {
        haptic()
        var current = expression
        if (justEvaluated) {
            justEvaluated = false
            val continues = token in CONTINUATION_TOKENS
            if (!continues) current = ""
        }
        when (token) {
            "+", "-", "*", "/", "^" -> {
                while (current.isNotEmpty() && current.last() in "+-*/^") current = current.dropLast(1)
                if (current.isEmpty()) {
                    if (token == "-") current = "-"
                } else {
                    current += token
                }
            }
            "(" -> current += "("
            ")" -> {
                val (open, close) = parenCounts(current)
                if (open > close && current.isNotEmpty() && current.last() !in "+-*/^(") current += ")"
            }
            "%", "!" -> {
                if (current.isNotEmpty()) {
                    val last = current.last()
                    if (last.isDigit() || last == ')' || last == 'π' || last == 'e') current += token
                }
            }
            "." -> when {
                current.isEmpty() || current.last() in "+-*/^(" -> current += "0."
                current.last().isDigit() -> {
                    var i = current.length - 1
                    var hasDot = false
                    while (i >= 0 && (current[i].isDigit() || current[i] == '.')) {
                        if (current[i] == '.') {
                            hasDot = true
                            break
                        }
                        i--
                    }
                    if (!hasDot) current += "."
                }
                else -> Unit // ignored after ")" or constants
            }
            else -> {
                if (token.length == 1 && token[0].isDigit()) {
                    val lastIndex = current.length - 1
                    if (lastIndex >= 0 && current[lastIndex] == '0' &&
                        (lastIndex == 0 || current[lastIndex - 1] in "+-*/^(")
                    ) {
                        current = current.dropLast(1) + token
                    } else {
                        current += token
                    }
                } else {
                    current += token
                }
            }
        }
        if (current.length > CalculatorEngine.MAX_INPUT_LENGTH) {
            notify("Maximum length reached")
        } else {
            expression = current
        }
    }

    val (openParens, closeParens) = parenCounts(expression)
    val parenLabel = if (!justEvaluated && openParens > closeParens &&
        expression.isNotEmpty() && expression.last() !in "+-*/^("
    ) ")" else "("

    val preview = remember(expression, degrees, justEvaluated) {
        computePreview(expression, degrees, justEvaluated)
    }

    val display = if (expression.isEmpty()) "0" else pretty(expression)
    LaunchedEffect(display) {
        scrollState.scrollTo(scrollState.maxValue)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp),
        ) {
            // Top controls: history, DEG/RAD, scientific keys toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { showHistory = true; haptic() }) {
                    Icon(Icons.Rounded.History, contentDescription = "History")
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { repo.updateAngleDegrees(!degrees); haptic() }) {
                    Text(
                        text = if (degrees) "DEG" else "RAD",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { sciExpanded = !sciExpanded; haptic() }) {
                    Icon(
                        imageVector = Icons.Rounded.Functions,
                        contentDescription = if (sciExpanded) "Hide scientific keys" else "Show scientific keys",
                        tint = if (sciExpanded) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Display
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.22f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.End,
            ) {
                val fontSize = when {
                    display.length <= 10 -> 56.sp
                    display.length <= 15 -> 46.sp
                    display.length <= 22 -> 36.sp
                    else -> 28.sp
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scrollState),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(
                        text = display,
                        fontSize = fontSize,
                        lineHeight = fontSize * 1.15f,
                        fontWeight = FontWeight.Normal,
                        color = if (expression.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (preview != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "= $preview",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            if (sciExpanded) {
                ScientificStrip(onToken = { input(it) })
            }

            Keypad(
                parenLabel = parenLabel,
                onToken = { input(it) },
                onClear = { clearAll() },
                onParens = { smartParen() },
                onBackspace = { backspace() },
                onEquals = { submit() },
            )
        }
    }

    if (showSetup) {
        PinSetupDialog(
            repo = repo,
            onCreated = { showSetup = false },
        )
    }

    if (showHistory) {
        ModalBottomSheet(onDismissRequest = { showHistory = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "History",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    if (history.isNotEmpty()) {
                        TextButton(onClick = {
                            history = emptyList()
                            repo.saveHistory(emptyList())
                        }) { Text("Clear") }
                    }
                }
                if (history.isEmpty()) {
                    Text(
                        text = "Your calculations will appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 32.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                    ) {
                        items(history) { entry ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptic()
                                        expression = entry.expression
                                        justEvaluated = false
                                        showHistory = false
                                    }
                                    .padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.End,
                            ) {
                                Text(
                                    text = entry.expression,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                                Text(
                                    text = "= ${entry.result}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Keypad
// -------------------------------------------------------------------------------------------------

private enum class KeyStyle { DIGIT, FUNCTION, OPERATOR, EQUALS }

private data class CalcKey(
    val label: String = "",
    val icon: ImageVector? = null,
    val style: KeyStyle,
    val onClick: () -> Unit,
)

@Composable
private fun ColumnScope.Keypad(
    parenLabel: String,
    onToken: (String) -> Unit,
    onClear: () -> Unit,
    onParens: () -> Unit,
    onBackspace: () -> Unit,
    onEquals: () -> Unit,
) {
    fun digit(label: String) = CalcKey(label, style = KeyStyle.DIGIT) { onToken(label) }
    fun op(label: String, token: String) = CalcKey(label, style = KeyStyle.OPERATOR) { onToken(token) }
    fun fn(label: String, token: String) = CalcKey(label, style = KeyStyle.FUNCTION) { onToken(token) }

    val rows = listOf(
        listOf(
            CalcKey("AC", style = KeyStyle.FUNCTION, onClick = onClear),
            CalcKey(parenLabel, style = KeyStyle.FUNCTION, onClick = onParens),
            fn("%", "%"),
            op("÷", "/"),
        ),
        listOf(digit("7"), digit("8"), digit("9"), op("×", "*")),
        listOf(digit("4"), digit("5"), digit("6"), op("−", "-")),
        listOf(digit("1"), digit("2"), digit("3"), op("+", "+")),
        listOf(
            CalcKey(icon = Icons.AutoMirrored.Rounded.Backspace, style = KeyStyle.FUNCTION, onClick = onBackspace),
            digit("0"),
            digit("."),
            CalcKey("=", style = KeyStyle.EQUALS, onClick = onEquals),
        ),
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
    ) {
        val gap = 6.dp
        val cell = minOf((maxWidth - gap * 4) / 4, (maxHeight - gap * 6) / 5).coerceAtLeast(24.dp)
        val colors = MaterialTheme.colorScheme

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            rows.forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    row.forEach { key ->
                        val container: Color
                        val content: Color
                        when (key.style) {
                            KeyStyle.DIGIT -> {
                                container = colors.surfaceContainerHighest
                                content = colors.onSurface
                            }
                            KeyStyle.FUNCTION -> {
                                container = colors.tertiaryContainer
                                content = colors.onTertiaryContainer
                            }
                            KeyStyle.OPERATOR -> {
                                container = colors.primaryContainer
                                content = colors.onPrimaryContainer
                            }
                            KeyStyle.EQUALS -> {
                                container = colors.primary
                                content = colors.onPrimary
                            }
                        }
                        Surface(
                            onClick = key.onClick,
                            shape = CircleShape,
                            color = container,
                            contentColor = content,
                            modifier = Modifier.size(cell),
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (key.icon != null) {
                                    Icon(
                                        imageVector = key.icon,
                                        contentDescription = "Backspace",
                                        modifier = Modifier.size((cell.value * 0.36f).dp),
                                    )
                                } else {
                                    val textSize = if (key.label.length >= 2) {
                                        (cell.value * 0.23f).coerceAtLeast(13f).sp
                                    } else {
                                        (cell.value * 0.38f).coerceAtLeast(18f).sp
                                    }
                                    Text(
                                        text = key.label,
                                        fontSize = textSize,
                                        fontWeight = if (key.style == KeyStyle.EQUALS) FontWeight.Medium else FontWeight.Normal,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(gap))
            }
        }
    }
}

@Composable
private fun ScientificStrip(onToken: (String) -> Unit) {
    val tokens = listOf(
        "sin(" to "sin", "cos(" to "cos", "tan(" to "tan",
        "asin(" to "sin⁻¹", "acos(" to "cos⁻¹", "atan(" to "tan⁻¹",
        "ln(" to "ln", "log(" to "log", "abs(" to "|x|",
        "√(" to "√", "^" to "xʸ", "!" to "n!", "π" to "π", "e" to "e",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tokens.forEach { (token, label) ->
            Surface(
                onClick = { onToken(token) },
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.height(40.dp),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = label, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// First-run PIN setup
// -------------------------------------------------------------------------------------------------

@Composable
private fun PinSetupDialog(repo: VaultRepository, onCreated: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun sanitize(value: String): String = value.filter { it.isDigit() }.take(VaultCrypto.MAX_PIN_LENGTH)

    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        icon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
        title = { Text("Create your vault PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Pick 4–8 digits, not starting with 0. Later, type this PIN on the calculator and press = to open your hidden vault. For any other calculation the app works like a normal calculator.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = sanitize(it); error = null },
                    label = { Text("PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = sanitize(it); error = null },
                    label = { Text("Confirm PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Text(
                    text = "There is no PIN recovery. If you forget the PIN, vault contents cannot be decrypted.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = {
                    when {
                        pin.length !in VaultCrypto.MIN_PIN_LENGTH..VaultCrypto.MAX_PIN_LENGTH ->
                            error = "PIN must be 4–8 digits"
                        pin.startsWith("0") -> error = "PIN can't start with 0"
                        pin != confirm -> error = "PINs do not match"
                        else -> {
                            busy = true
                            scope.launch {
                                val ok = repo.createPin(pin)
                                busy = false
                                if (ok) onCreated() else error = "Could not create the vault. Please try again."
                            }
                        }
                    }
                },
            ) {
                Text(if (busy) "Creating…" else "Create vault")
            }
        },
    )
}

// -------------------------------------------------------------------------------------------------
// Helpers
// -------------------------------------------------------------------------------------------------

private const val MAX_HISTORY = 50

private val FUNCTION_TOKENS = listOf(
    "asin(", "acos(", "atan(", "sqrt(", "sin(", "cos(", "tan(", "log(", "ln(", "abs(", "√(",
)

private val CONTINUATION_TOKENS = setOf("+", "-", "*", "/", "^", "%", "!")

private fun parenCounts(text: String): Pair<Int, Int> {
    var open = 0
    var close = 0
    for (ch in text) {
        if (ch == '(') open++
        if (ch == ')') close++
    }
    return open to close
}

/** Pretty display: × ÷ and a true minus sign, but keeps the "-" in scientific exponents. */
internal fun pretty(expression: String): String =
    expression
        .replace('*', '×')
        .replace('/', '÷')
        .replace(Regex("(?<![Ee])-"), "−")

internal fun computePreview(expression: String, degrees: Boolean, justEvaluated: Boolean): String? {
    if (justEvaluated || expression.isEmpty()) return null
    if (expression.matches(Regex("-?[0-9.]*"))) return null

    val direct = CalculatorEngine.evaluate(expression, degrees)
    if (direct is EvalResult.Success) return CalculatorEngine.format(direct.value)
    if (direct is EvalResult.Failure && direct.message != "Format error") return null

    // Let the preview keep up while the expression ends in an operator: "12+3+" → 15.
    var trimmed = expression.trimEnd()
    var changed = false
    while (trimmed.isNotEmpty() && trimmed.last() in "+-*/^") {
        trimmed = trimmed.dropLast(1)
        changed = true
    }
    if (!changed || trimmed.isEmpty()) return null
    val retry = CalculatorEngine.evaluate(trimmed, degrees) as? EvalResult.Success ?: return null
    return CalculatorEngine.format(retry.value)
}

private fun seconds(millis: Long): Long = ceil(millis / 1000.0).toLong().coerceAtLeast(1L)
