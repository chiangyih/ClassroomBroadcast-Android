package tw.edu.hhvs.classroombroadcast.sender.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import tw.edu.hhvs.classroombroadcast.sender.BuildConfig
import tw.edu.hhvs.classroombroadcast.sender.ui.theme.ClassroomBroadcastTheme

@Composable
fun AboutScreen(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "教室即時廣播發送端（Android）",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = "版本 ${BuildConfig.VERSION_NAME} · 相容 Windows 發送端 1.6.1 / 接收端 1.4.1 協定",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    Text(
                        text = "• 純文字通知：對稱式 UDP 55000 單播（UTF-8 JSON，上限 1,400 bytes、500 字元）。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "• 附圖通知：明文 TCP 55000（CBI1 / CBA1 協定），單張 JPEG 或 PNG（自動縮圖壓縮至 ≤ 512 KiB、≤ 1600×1600 px），須搭配文字。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "簡易操作說明",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = "1. 匯入或新增教室：首次使用請至「教室管理」匯入 Excel（.xlsx）或 Windows 版 classrooms.json，也可直接手動新增教室。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "2. 選擇對象與輸入訊息：在「廣播發送」點選「選擇教室」勾選目標，或開啟「臨時指定電腦」輸入單播 IPv4 位址，輸入廣播文字後按「立即發送廣播」。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "3. 附圖廣播：可由相簿選圖、直接拍照，或從其他 App 分享圖片至此 App；超過規格的圖片會自動依 EXIF 方向校正並壓縮至 512 KiB 以內。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "4. 回覆狀態判讀：「已顯示」僅確認接收端畫面已出現，不代表已閱讀；「已排隊」代表接收端尚有未讀訊息，後續不會自動更新狀態。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "5. 停止等待：會停止尚未確認目標的重送與等待，無法撤回已顯示的通知。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Excel（.xlsx）匯入格式",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = "第一個工作表第一列須包含下列五個欄名（不可含公式，最多 1,000 筆）：",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "RoomId ｜ RoomName ｜ IpAddress ｜ Port ｜ DefaultSelected",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                    Text(
                        text = "• IpAddress 須為標準 IPv4 單播位址；Port 範圍 1–65535；DefaultSelected 填 true/false 或 1/0。\n" +
                            "• 教室 ID 與 IP／埠組合不可重複；匯入取代前會自動建立 .bak 備份。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "網路與安全提醒",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = "現行 UDP、TCP 通訊採明文傳輸且未驗證發送者身分，請確認手機已連上校內授權 Wi-Fi／區網，並僅傳送校內公開通知內容。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "國立新化高工 資訊科",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )
        }
    }
}

@Preview(name = "說明與版本 - 淺色", showBackground = true, widthDp = 412, heightDp = 880)
@Composable
private fun AboutScreenPhoneLightPreview() {
    ClassroomBroadcastTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            AboutScreen()
        }
    }
}

@Preview(
    name = "說明與版本 - 深色",
    showBackground = true,
    widthDp = 412,
    heightDp = 880,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun AboutScreenPhoneDarkPreview() {
    ClassroomBroadcastTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            AboutScreen()
        }
    }
}
