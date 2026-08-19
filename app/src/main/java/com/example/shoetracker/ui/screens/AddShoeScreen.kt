package com.example.shoetracker.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shoetracker.ui.UiState

@Composable
fun AddShoeScreen(
    uiState: UiState, 
    onInitializeTag: (String) -> Unit, 
    onAddWithoutNfc: (String) -> Unit,
    onNavigateBack: () -> Unit
) {
    var shoeName by remember { mutableStateOf("") }
    var isReadyToTap by remember { mutableStateOf(false) }

    LaunchedEffect(uiState) {
        if (uiState is UiState.Success) {
            isReadyToTap = false
            shoeName = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Add New Shoe", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Enter a name for your shoe. You can pair it with an NFC tag or add it directly.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(32.dp))
        
        OutlinedTextField(
            value = shoeName,
            onValueChange = { shoeName = it },
            label = { Text("Shoe Name (e.g. Marathon Trainers)") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isReadyToTap,
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                focusedLabelColor = MaterialTheme.colorScheme.primary
            )
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        Button(
            onClick = { 
                isReadyToTap = true
                onInitializeTag(shoeName.trim())
            },
            enabled = shoeName.isNotBlank() && !isReadyToTap,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Text("Initialize NFC Tag", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        
        Spacer(modifier = Modifier.height(12.dp))
        
        OutlinedButton(
            onClick = {
                onAddWithoutNfc(shoeName.trim())
            },
            enabled = shoeName.isNotBlank() && !isReadyToTap,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("Add Without NFC", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        if (isReadyToTap) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Hold phone to a blank NFC tag...", 
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.Medium
                    )
                    TextButton(onClick = { isReadyToTap = false }) {
                        Text("Cancel", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        when (uiState) {
            is UiState.Loading -> CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            is UiState.Success -> Text(uiState.message, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            is UiState.Error -> Text("Error: ${uiState.error}", color = MaterialTheme.colorScheme.error)
            else -> {}
        }
        
        Spacer(modifier = Modifier.weight(1f))
        OutlinedButton(
            onClick = onNavigateBack,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("Back to Collection", color = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}
