package com.subdebt.nativeapp.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainPersonListItem
import com.subdebt.nativeapp.state.NewPersonFormState
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun NewPersonSheet(
    form: NewPersonFormState,
    onNameChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
    existingPeople: List<DomainPersonListItem> = emptyList(),
) {
    if (!form.isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    var importNote by remember { mutableStateOf<String?>(null) }

    val contactPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
            if (uri != null) {
                val picked = resolvePickedContact(context, uri)
                if (!picked.name.isNullOrBlank()) {
                    onNameChange(picked.name)
                }
                if (!picked.phone.isNullOrBlank()) {
                    onPhoneChange(picked.phone)
                    importNote = "Contact imported."
                } else if (!picked.name.isNullOrBlank()) {
                    importNote = "Name imported. Add phone manually if needed."
                } else {
                    importNote = "Could not read contact details."
                }
            }
        }

    val duplicateMatch =
        remember(form.name, form.phone, existingPeople) {
            findPotentialDuplicate(form.name, form.phone, existingPeople)
        }

    LaunchedEffect(form.isOpen) {
        importNote = null
        runCatching { focusRequester.requestFocus() }
    }

    BottomSheetScaffold(onDismissRequest = onDismiss) {
        Text(
            text = "New person",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Duplicate names stay separate with unique ledger IDs.",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        SubDebtButton(
            text = "Pick from contacts",
            onClick = { runCatching { contactPicker.launch(null) } },
            variant = SubDebtButtonVariant.TONAL,
            leadingIcon = Icons.Outlined.Contacts,
            enabled = !form.isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        )
        importNote?.let { note ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = note,
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        SubDebtTextField(
            value = form.name,
            onValueChange = {
                importNote = null
                onNameChange(it)
            },
            label = "Name",
            placeholder = "Full name or nickname",
            error = form.errorMessage,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.focusRequester(focusRequester),
        )
        Spacer(modifier = Modifier.height(12.dp))
        SubDebtTextField(
            value = form.phone,
            onValueChange = {
                importNote = null
                onPhoneChange(it)
            },
            label = "Phone (optional)",
            placeholder = "Kept on this device only",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        )
        duplicateMatch?.let { match ->
            Spacer(modifier = Modifier.height(12.dp))
            val shape = RoundedCornerShape(metrics.radiusSmall)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(palette.overdueSoft, shape)
                        .border(BorderStroke(1.dp, palette.overdue.copy(alpha = 0.35f)), shape)
                        .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = palette.overdue,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text =
                        "${match.person.displayName} is already in your ledger. " +
                            "Adding creates a separate contact.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SubDebtButton(
                text = "Cancel",
                onClick = onDismiss,
                variant = SubDebtButtonVariant.SECONDARY,
                enabled = !form.isSubmitting,
                modifier = Modifier.weight(1f),
            )
            SubDebtButton(
                text = "Add person",
                onClick = onSubmit,
                loading = form.isSubmitting,
                modifier = Modifier.weight(1.4f),
            )
        }
    }
}

private data class PickedContact(
    val name: String? = null,
    val phone: String? = null,
)

private fun resolvePickedContact(
    context: Context,
    contactUri: Uri,
): PickedContact {
    var displayName: String? = null
    var contactId: String? = null
    var hasPhone = false
    runCatching {
        context.contentResolver
            .query(
                contactUri,
                arrayOf(
                    ContactsContract.Contacts._ID,
                    ContactsContract.Contacts.DISPLAY_NAME,
                    ContactsContract.Contacts.HAS_PHONE_NUMBER,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                    val phoneIdx = cursor.getColumnIndex(ContactsContract.Contacts.HAS_PHONE_NUMBER)
                    if (idIdx >= 0) contactId = cursor.getString(idIdx)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    if (phoneIdx >= 0) hasPhone = cursor.getInt(phoneIdx) > 0
                }
            }
    }

    var phoneNumber: String? = null
    if (hasPhone && !contactId.isNullOrBlank()) {
        phoneNumber =
            runCatching {
                context.contentResolver
                    .query(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                        "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                        arrayOf(contactId),
                        null,
                    )?.use { phoneCursor ->
                        if (phoneCursor.moveToFirst()) {
                            val numIdx =
                                phoneCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                            if (numIdx >= 0) phoneCursor.getString(numIdx) else null
                        } else {
                            null
                        }
                    }
            }.getOrNull()
    }

    return PickedContact(
        name = displayName?.trim()?.takeIf { it.isNotEmpty() },
        phone = phoneNumber?.trim()?.takeIf { it.isNotEmpty() },
    )
}

private fun findPotentialDuplicate(
    rawName: String,
    rawPhone: String,
    existingPeople: List<DomainPersonListItem>,
): DomainPersonListItem? {
    if (existingPeople.isEmpty()) return null
    val normName = rawName.trim().lowercase()
    val normPhone = rawPhone.filter { it.isDigit() }
    if (normName.isEmpty() && normPhone.length < 5) return null
    return existingPeople.firstOrNull { item ->
        val existingName =
            item.person.displayName
                .trim()
                .lowercase()
        val existingPhone =
            item.person.phone
                .orEmpty()
                .filter { it.isDigit() }
        val nameMatches = normName.isNotEmpty() && existingName == normName
        val phoneMatches =
            when {
                normPhone.length >= 7 && existingPhone.length >= 7 ->
                    normPhone.takeLast(7) == existingPhone.takeLast(7)
                normPhone.length >= 5 && existingPhone.isNotEmpty() ->
                    normPhone == existingPhone
                else -> false
            }
        nameMatches || phoneMatches
    }
}
