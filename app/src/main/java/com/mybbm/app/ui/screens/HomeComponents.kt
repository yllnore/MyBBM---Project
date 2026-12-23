package com.mybbm.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mybbm.app.R

/**
 * Sub-komponen Input Field standar yang bersih dan konsisten dengan desain Figma/Mockup.
 * Mendukung kontrol kursor presisi menggunakan [TextFieldValue].
 */
@Composable
internal fun EditableInputField(
    textFieldValue: TextFieldValue,
    placeholder: String,
    iconResId: Int?,
    isActive: Boolean,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onExplicitTap: () -> Unit = {},
    onValueChange: (TextFieldValue) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    imeAction: ImeAction = ImeAction.Default,
    onImeAction: () -> Unit = {},
    onIconClick: (() -> Unit)? = null,
    onIconPositioned: ((Rect) -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .background(color = Color(0xFFCCDEFC), shape = RoundedCornerShape(8.dp))
            .border(
                width = if (isActive) 1.8.dp else 1.3.dp,
                color = if (isActive) Color(0xFF7542EF) else Color(0xFF303B65),
                shape = RoundedCornerShape(8.dp)
            )
            .clickable {
                onExplicitTap()
                focusRequester.requestFocus()
                onFocusChanged(true)
            }
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = textFieldValue,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Default,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF11133E)
                ),
                cursorBrush = SolidColor(Color(0xFF7542EF)),
                keyboardOptions = KeyboardOptions(imeAction = imeAction),
                keyboardActions = KeyboardActions(
                    onDone = { onImeAction() },
                    onNext = { onImeAction() },
                    onSearch = { onImeAction() }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focusState ->
                        onFocusChanged(focusState.isFocused)
                    },
                decorationBox = { innerTextField ->
                    if (textFieldValue.text.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = TextStyle(
                                fontSize = 15.sp,
                                fontFamily = FontFamily.Default,
                                fontWeight = FontWeight.Normal,
                                color = Color(0xFF11133E)
                            )
                        )
                    }
                    innerTextField()
                }
            )
        }

        if (iconResId != null) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .onGloballyPositioned { coords ->
                        onIconPositioned?.invoke(coords.boundsInRoot())
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (onIconClick != null) {
                            onIconClick()
                        } else {
                            focusRequester.requestFocus()
                            onFocusChanged(true)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = iconResId),
                    contentDescription = placeholder,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

// Sub-komponen Tombol Melayang di Map
@Composable
internal fun FloatingMapAction(
    iconResId: Int,
    isLoading: Boolean = false,
    onClick: () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .shadow(6.dp, CircleShape)
            .background(Color(0xFFC0BEF8), CircleShape)
            .clickable(enabled = !isLoading) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.5.dp,
                color = Color(0xFF11133E)
            )
        } else {
            Image(
                painter = painterResource(id = iconResId),
                contentDescription = "Map Action",
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
internal fun MapPickBackButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .statusBarsPadding()
            .padding(top = 16.dp, start = 24.dp)
            .width(51.dp)
            .height(49.dp)
            .shadow(
                elevation = 7.dp,
                shape = RoundedCornerShape(13.dp),
                spotColor = Color(0x40000000),
                ambientColor = Color(0x40000000)
            )
            .clip(RoundedCornerShape(13.dp))
            .background(
                color = Color(0xFFBDB8F8),
                shape = RoundedCornerShape(13.dp)
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_map_pick_back),
            contentDescription = "Kembali dari pilih lokasi",
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
internal fun EstimatedDistanceRow(distanceText: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFB5B3F2), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Jarak Estimasi:",
            style = TextStyle(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF11133E)
            )
        )
        Text(
            text = distanceText,
            style = TextStyle(
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF7542EF)
            )
        )
    }
}

@Composable
internal fun EnableLocationDialog(onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFF3F1FF),
        title = {
            Text(
                text = "GPS / Lokasi Belum Aktif",
                fontWeight = FontWeight.Bold,
                color = Color(0xFF090F59)
            )
        },
        text = {
            Text(
                text = "Fitur lokasi (GPS) di HP Anda sedang mati. Aktifkan lokasi terlebih dahulu untuk mendeteksi posisi Anda saat ini.",
                color = Color(0xFF303B65)
            )
        },
        confirmButton = {
            Button(
                onClick = onOpenSettings,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7542EF))
            ) {
                Text("Buka Pengaturan", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss
            ) {
                Text("Batal", color = Color(0xFF303B65))
            }
        }
    )
}
