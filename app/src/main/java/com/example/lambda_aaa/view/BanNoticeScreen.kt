package com.example.lambda_aaa.view

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lambda_aaa.ui.theme.Background
import com.example.lambda_aaa.ui.theme.BorderColor
import com.example.lambda_aaa.ui.theme.HeaderColor
import com.example.lambda_aaa.ui.theme.SubText
import androidx.compose.material3.MaterialTheme
private val WarningRed = Color(0xFFAD423B)
private val WarningBackground = Color(0xFFF7E5E2)
private val WarningBorder = Color(0xFFE8C8C3)


@Composable
fun BanNoticeScreen(
    banReason: String = "(Reason is Unspecified)",
) {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
    ) {

        BanTopBar()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = 16.dp,
                    vertical = 24.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Spacer(modifier = Modifier.height(22.dp))

            Surface(
                modifier = Modifier.size(116.dp),
                shape = CircleShape,
                color = WarningBackground,
                border = BorderStroke(
                    1.dp,
                    WarningBorder
                )
            ) {
                Box(
                    contentAlignment = Alignment.Center
                ) {

                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = "Account banned warning",
                        tint = WarningRed,
                        modifier = Modifier.size(76.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Your account has been banned",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = HeaderColor,
                textAlign = TextAlign.Center,
                lineHeight = 29.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Ban explanation
            Text(
                text = "Your account has been restricted by the administration team due to behavior that violates the application policies.",
                fontSize = 14.sp,
                color = SubText,
                textAlign = TextAlign.Center,
                lineHeight = 22.sp
            )

            Spacer(modifier = Modifier.height(28.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, BorderColor)
            ) {

                Column(
                    modifier = Modifier.padding(16.dp)
                ) {

                    Text(
                        text = "Reason for Ban",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HeaderColor
                    )

                    Spacer(modifier = Modifier.height(9.dp))

                    Text(
                        text = banReason,
                        fontSize = 13.sp,
                        color = SubText,
                        lineHeight = 20.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = WarningBackground,
                border = BorderStroke(
                    1.dp,
                    WarningBorder
                )
            ) {

                Column(
                    modifier = Modifier.padding(
                        horizontal = 14.dp,
                        vertical = 13.dp
                    )
                ) {

                    Text(
                        text = "Important notice",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WarningRed
                    )


                    Spacer(modifier = Modifier.height(6.dp))


                    Text(
                        text = "Access to your profile and campsite-reservation features has been restricted. Your data and entries (Lottery Entries, Owned Campsites, etc,) have all been automatically removed.",
                        fontSize = 12.sp,
                        color = HeaderColor,
                        lineHeight = 20.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun BanTopBar() {

    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "Account status",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = HeaderColor,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(BorderColor)
        )
    }
}