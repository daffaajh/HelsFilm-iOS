package com.anyfilm.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anyfilm.app.data.backend.BackendException
import com.anyfilm.app.data.backend.BillingStatusDto
import com.anyfilm.app.data.backend.SharedBackendClient
import com.anyfilm.app.theme.EditorialType
import com.anyfilm.app.theme.Gold
import com.anyfilm.app.theme.Graphite
import com.anyfilm.app.theme.HairlineDark
import com.anyfilm.app.theme.Ink
import com.anyfilm.app.theme.JazeeraOrange
import com.anyfilm.app.theme.LiveRed
import com.anyfilm.app.theme.Spacing
import com.anyfilm.app.theme.Success
import com.anyfilm.app.theme.SurfaceDark
import com.anyfilm.app.theme.SurfaceHigher
import com.anyfilm.app.theme.TextHeadline
import com.anyfilm.app.theme.TextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val DEFAULT_PLUS_BENEFITS = listOf(
    "Hubungkan & tonton di perangkat TV (Android TV / Google TV)",
    "Pindah tontonan (handoff) langsung dari iPhone/iPad ke TV",
    "Sinkronisasi riwayat & watchlist lintas perangkat",
    "Download offline tetap gratis untuk semua plan",
)

/** Formats an Indonesian Rupiah integer without JVM-only NumberFormat. */
internal fun formatIdr(amount: Int): String {
    val digits = amount.coerceAtLeast(0).toString()
    val out = StringBuilder()
    for (i in digits.indices) {
        if (i > 0 && (digits.length - i) % 3 == 0) out.append('.')
        out.append(digits[i])
    }
    return "Rp $out"
}

/**
 * Compact plan badge for Profile / Account headers:
 * shows `HELSFILM PLUS` with remaining days when active, or `FREE`.
 */
@Composable
fun PlanStatusBadge(
    isPlus: Boolean,
    daysLeft: Int = 0,
    modifier: Modifier = Modifier,
) {
    val accent = if (isPlus) Gold else TextSecondary
    val bg = if (isPlus) Gold.copy(alpha = 0.14f) else SurfaceHigher
    val borderColor = if (isPlus) Gold.copy(alpha = 0.45f) else Graphite
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, borderColor, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (isPlus) Gold else TextSecondary),
        )
        Text(
            text = if (isPlus) {
                if (daysLeft > 0) "HELSFILM PLUS · $daysLeft hari tersisa" else "HELSFILM PLUS"
            } else {
                "FREE"
            },
            style = EditorialType.caption.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
            ),
            color = accent,
        )
    }
}

/**
 * Modal showing HelsFilm Plus (Rp 12.000 / bulan) benefits and a direct voucher
 * code redemption form (`HELS-XXXX-XXXX`).
 */
@Composable
fun PlanVoucherDialog(
    initialStatus: BillingStatusDto? = null,
    onDismiss: () -> Unit,
    onStatusUpdated: (BillingStatusDto) -> Unit = {},
) {
    val client = SharedBackendClient
    val scope = rememberCoroutineScope()

    var status by remember {
        mutableStateOf(
            initialStatus ?: BillingStatusDto(
                plan = client.currentUser?.plan ?: "free",
                isPlus = client.currentUser?.isPlus ?: false,
                expiresAt = client.currentUser?.planExpiresAt,
            ),
        )
    }
    var loadingStatus by remember { mutableStateOf(false) }
    var voucherInput by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (!client.isLoggedIn) return@LaunchedEffect
        loadingStatus = true
        try {
            val fresh = client.billingStatus()
            status = fresh
            onStatusUpdated(fresh)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Keep initialStatus / cached user plan when status fetch fails offline.
        } finally {
            loadingStatus = false
        }
    }

    fun submitVoucher() {
        val cleanCode = voucherInput.trim().uppercase()
        if (busy) return
        if (!client.isLoggedIn) {
            error = "Masuk ke akun terlebih dahulu untuk mengaktifkan voucher."
            return
        }
        if (cleanCode.isEmpty()) {
            error = "Masukkan kode voucher terlebih dahulu."
            return
        }
        busy = true
        error = null
        successMessage = null
        scope.launch {
            try {
                val updated = client.redeemVoucher(cleanCode)
                status = updated
                voucherInput = ""
                successMessage = if (updated.daysLeft > 0) {
                    "Voucher berhasil diaktifkan! HelsFilm Plus aktif (${updated.daysLeft} hari tersisa)."
                } else {
                    "Voucher berhasil diaktifkan! Akun Anda sekarang HelsFilm Plus."
                }
                onStatusUpdated(updated)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = when (e) {
                    is BackendException -> e.message?.takeIf { it.isNotBlank() } ?: "Kode voucher tidak valid atau sudah digunakan."
                    else -> friendlyErrorMessage(e.message.orEmpty())
                }
            } finally {
                busy = false
            }
        }
    }

    val planTitle = status.planName.ifBlank { "HelsFilm Plus" }
    val priceLabel = "${formatIdr(if (status.priceIdr > 0) status.priceIdr else 12000)} / bulan"
    val benefits = status.benefits.ifEmpty { DEFAULT_PLUS_BENEFITS }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = SurfaceDark,
        title = {
            Column {
                Text(
                    text = planTitle,
                    style = EditorialType.headlineSm,
                    color = TextHeadline,
                )
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = priceLabel,
                    style = EditorialType.bodySm.copy(fontWeight = FontWeight.Bold),
                    color = Gold,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                PlanStatusBadge(
                    isPlus = status.isPlus,
                    daysLeft = status.daysLeft,
                )
                if (loadingStatus) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = "Memeriksa status plan…",
                        style = EditorialType.caption,
                        color = TextSecondary,
                    )
                }

                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = "KEUNTUNGAN PLUS",
                    style = EditorialType.labelBlack,
                    color = TextHeadline,
                )
                Spacer(Modifier.height(Spacing.sm))

                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    benefits.forEach { benefit ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(JazeeraOrange),
                            )
                            Spacer(Modifier.width(Spacing.sm))
                            Text(
                                text = benefit,
                                style = EditorialType.bodySm,
                                color = TextSecondary,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.lg))
                HorizontalDivider(color = HairlineDark)
                Spacer(Modifier.height(Spacing.md))

                Text(
                    text = "Masukkan Kode Voucher",
                    style = EditorialType.headlineSm,
                    color = TextHeadline,
                )
                Spacer(Modifier.height(Spacing.xs))
                OutlinedTextField(
                    value = voucherInput,
                    onValueChange = { raw ->
                        voucherInput = raw.uppercase().take(32)
                        error = null
                    },
                    placeholder = {
                        Text("HELS-XXXX-XXXX", style = EditorialType.bodySm, color = TextSecondary)
                    },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextHeadline,
                        unfocusedTextColor = TextHeadline,
                        disabledTextColor = TextSecondary,
                        focusedBorderColor = JazeeraOrange,
                        unfocusedBorderColor = Graphite,
                        focusedLabelColor = JazeeraOrange,
                        unfocusedLabelColor = TextSecondary,
                        cursorColor = JazeeraOrange,
                    ),
                )

                error?.let { msg ->
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = msg,
                        style = EditorialType.caption,
                        color = LiveRed,
                    )
                }

                successMessage?.let { msg ->
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = msg,
                        style = EditorialType.caption,
                        color = Success,
                    )
                }

                Spacer(Modifier.height(Spacing.md))

                Button(
                    onClick = { submitVoucher() },
                    enabled = !busy && voucherInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JazeeraOrange,
                        contentColor = Ink,
                        disabledContainerColor = Graphite,
                        disabledContentColor = TextSecondary,
                    ),
                ) {
                    Text(
                        text = if (busy) "Mengaktifkan…" else "Aktifkan Voucher",
                        style = EditorialType.button,
                    )
                }
            }
        },
        confirmButton = {
            Text(
                text = "Tutup",
                style = EditorialType.button,
                color = TextSecondary,
                modifier = Modifier
                    .clickable(enabled = !busy) { onDismiss() }
                    .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            )
        },
    )
}
