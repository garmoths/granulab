package com.example.granularreport.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.R
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.ui.components.XyPadCanvas
import com.example.granularreport.ui.components.pressScale
import com.example.granularreport.ui.theme.*

@Composable
fun XyPadScreen(viewModel: GranularViewModel) {
    val padX by viewModel.xyPadX.collectAsState()
    val padY by viewModel.xyPadY.collectAsState()
    val xMap by viewModel.xMapping.collectAsState()
    val yMap by viewModel.yMapping.collectAsState()

    val mapOptions = listOf(
        stringResource(R.string.xy_map_grain_size),
        stringResource(R.string.xy_map_density),
        stringResource(R.string.xy_map_pitch),
        stringResource(R.string.xy_map_spray),
        stringResource(R.string.xy_map_random)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        // ── XY PAD ────────────────────────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(SurfaceDark, RoundedCornerShape(12.dp))
                .padding(14.dp)
        ) {
            // Köşe Etiketleri
            Text("X · ${mapOptions[xMap]}", color = NeonCyan, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.align(Alignment.TopStart))
            Text("Y · ${mapOptions[yMap]}", color = NeonPurple, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.align(Alignment.TopEnd))
            
            // Pad Çizimi
            XyPadCanvas(
                xValue = padX,
                yValue = padY,
                onValueChange = { x, y -> viewModel.setXyPad(x, y) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 16.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ── Mapping Kontrolleri ───────────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MappingDropdown(
                label = stringResource(R.string.xy_x_mapping),
                selected = mapOptions[xMap],
                options = mapOptions,
                onSelect = { viewModel.setXMapping(it) },
                modifier = Modifier.weight(1f)
            )
            MappingDropdown(
                label = stringResource(R.string.xy_y_mapping),
                selected = mapOptions[yMap],
                options = mapOptions,
                onSelect = { viewModel.setYMapping(it) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun MappingDropdown(
    label: String,
    selected: String,
    options: List<String>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "dropdownArrow"
    )

    Column(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .pressScale()
                .clickable { expanded = true },
            color = SurfaceDark,
            shape = RoundedCornerShape(8.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(label, color = TextSecondary, fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(selected, color = TextPrimary, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                    Text("▾", color = NeonCyan, fontSize = 12.sp, modifier = Modifier.graphicsLayer { rotationZ = arrowRotation })
                }
            }
        }
        
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(SurfaceMid)
        ) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(
                    text = { Text(option, color = TextPrimary, fontSize = 14.sp) },
                    onClick = {
                        onSelect(index)
                        expanded = false
                    }
                )
            }
        }
    }
}
