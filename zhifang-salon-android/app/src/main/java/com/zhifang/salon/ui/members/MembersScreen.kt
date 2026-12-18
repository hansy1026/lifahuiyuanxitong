package com.zhifang.salon.ui.members

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.zhifang.salon.data.db.CardTemplateEntity
import com.zhifang.salon.data.db.GiftRecordEntity
import com.zhifang.salon.data.db.MemberEntity
import com.zhifang.salon.data.db.MemberPassEntity
import com.zhifang.salon.data.repo.SalonRepository
import com.zhifang.salon.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 全部会员列表界面：左侧 2 列网格列表 + 右侧会员完整信息详情与编辑面板 */
@Composable
fun MembersScreen(
    allMembers: List<MemberEntity>,
    selectedMemberId: Long?,
    templates: List<CardTemplateEntity>,
    allMemberPasses: List<MemberPassEntity>,
    allPendingGifts: List<GiftRecordEntity>,
    onSelectMember: (Long) -> Unit,
    onOpenNewMember: () -> Unit,
    onUpdateMemberProfile: (memberId: Long, name: String, phone: String, onDone: (Result<MemberEntity>) -> Unit) -> Unit,
    onDeleteMember: (memberId: Long) -> Unit,
    onGoToCashier: (MemberEntity) -> Unit
) {
    val selectedMember = remember(allMembers, selectedMemberId) {
        allMembers.firstOrNull { it.id == selectedMemberId } ?: allMembers.firstOrNull()
    }
    val passesByMember = remember(allMemberPasses) { allMemberPasses.groupBy { it.memberId } }
    val pendingGiftsByMember = remember(allPendingGifts) { allPendingGifts.groupBy { it.memberId } }

    var editingMember by remember { mutableStateOf<MemberEntity?>(null) }
    var deletingMember by remember { mutableStateOf<MemberEntity?>(null) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 26.dp, end = 26.dp, top = 20.dp, bottom = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // ===== 左侧：全部会员 2 列网格列表 =====
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 顶部抬头栏 + 本页专属「＋ 新会员」入口
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "全部会员档案",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = SalonColors.TextMain
                    )
                    Text(
                        text = "共 ${allMembers.size} 位会员",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = SalonColors.Slate,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(SalonColors.SlateSoft)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                // 全 App 唯一「＋ 新会员」快捷入口
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .frostedGlassSlate()
                        .clickable { onOpenNewMember() }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "新会员",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            if (allMembers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .salonCardSurface()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PeopleOutline,
                            contentDescription = null,
                            tint = SalonColors.Gold,
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = "暂无会员档案",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = SalonColors.TextMain
                        )
                        Text(
                            text = "点击右上角「＋ 新会员」建立第一位顾客档案，或前往设置页批量导入老会员 CSV。",
                            fontSize = 14.sp,
                            color = SalonColors.TextSub
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    items(allMembers, key = { it.id }) { member ->
                        val isSelected = selectedMember?.id == member.id
                        val memberPasses = passesByMember[member.id].orEmpty()
                        val totalRemainPasses = memberPasses.sumOf { it.remainCount }
                        val pendingGiftCount = pendingGiftsByMember[member.id].orEmpty().sumOf { it.count }

                        MemberGridCard(
                            member = member,
                            selected = isSelected,
                            totalRemainPasses = totalRemainPasses,
                            pendingGiftCount = pendingGiftCount,
                            onClick = { onSelectMember(member.id) }
                        )
                    }
                }
            }
        }

        // ===== 右侧：选中会员详细信息面板 =====
        MemberDetailSidePanel(
            member = selectedMember,
            templates = templates,
            memberPasses = selectedMember?.let { passesByMember[it.id].orEmpty() } ?: emptyList(),
            pendingGifts = selectedMember?.let { pendingGiftsByMember[it.id].orEmpty() } ?: emptyList(),
            onEditProfile = { editingMember = it },
            onRequestDelete = { deletingMember = it },
            onGoToCashier = onGoToCashier,
            modifier = Modifier
                .width(420.dp)
                .fillMaxHeight()
        )
    }

    // 编辑会员姓名与手机号弹窗
    editingMember?.let { target ->
        EditMemberProfileDialog(
            member = target,
            onDismiss = { editingMember = null },
            onSave = { newName, newPhone, onError ->
                onUpdateMemberProfile(target.id, newName, newPhone) { res ->
                    res.onSuccess {
                        editingMember = null
                    }.onFailure { err ->
                        onError(err.message ?: "保存失败，请重试")
                    }
                }
            }
        )
    }

    // 删除会员二次确认弹窗
    deletingMember?.let { target ->
        val remainPasses = passesByMember[target.id].orEmpty().sumOf { it.remainCount }
        DeleteMemberConfirmDialog(
            member = target,
            totalRemainPasses = remainPasses,
            onDismiss = { deletingMember = null },
            onConfirmDelete = {
                onDeleteMember(target.id)
                deletingMember = null
            }
        )
    }
}

@Composable
private fun MemberGridCard(
    member: MemberEntity,
    selected: Boolean,
    totalRemainPasses: Int,
    pendingGiftCount: Int,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val cardModifier = if (selected) {
        Modifier
            .shadow(12.dp, shape, ambientColor = Color(0x302A4359), spotColor = Color(0x302A4359))
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFF6F1E6))
                )
            )
            .border(2.dp, SalonColors.Slate, shape)
    } else {
        Modifier.salonCardSurface(shape = shape, elevation = 5.dp)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(cardModifier)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (selected) SalonColors.Slate else SalonColors.SlateSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = SalonRepository.avatarChar(member),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (selected) SalonColors.GoldBright else SalonColors.Slate
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = SalonRepository.displayName(member),
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = SalonColors.TextMain,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (pendingGiftCount > 0) {
                            Text(
                                text = "待领赠品",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF7D5B1E),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(SalonColors.GoldBg)
                                    .border(1.dp, SalonColors.GoldBorder, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = SalonRepository.displayPhone(member.phone),
                        fontSize = 13.sp,
                        color = SalonColors.TextSub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(SalonColors.Gold),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "已选中",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = SalonColors.BorderSoft, thickness = 1.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("储值余额", fontSize = 11.sp, color = SalonColors.TextMuted)
                Text(
                    text = SalonRepository.formatYuanFixed(member.balanceCents),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = SalonColors.Slate
                )
            }
            Text(
                text = if (totalRemainPasses > 0) "次卡余 $totalRemainPasses 次" else "暂无次卡",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (totalRemainPasses > 0) SalonColors.GoldDark else SalonColors.TextMuted,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (totalRemainPasses > 0) SalonColors.GoldBg else SalonColors.BgWarmTint)
                    .border(
                        1.dp,
                        if (totalRemainPasses > 0) SalonColors.GoldBorder else SalonColors.BorderSoft,
                        RoundedCornerShape(999.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun MemberDetailSidePanel(
    member: MemberEntity?,
    templates: List<CardTemplateEntity>,
    memberPasses: List<MemberPassEntity>,
    pendingGifts: List<GiftRecordEntity>,
    onEditProfile: (MemberEntity) -> Unit,
    onRequestDelete: (MemberEntity) -> Unit,
    onGoToCashier: (MemberEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA) }

    Column(
        modifier = modifier
            .shadow(14.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x262A4359), spotColor = Color(0x262A4359))
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xF8FFFFFF), Color(0xF0FAF6EE))
                )
            )
            .border(1.dp, Color.White, RoundedCornerShape(24.dp))
    ) {
        // 顶部香槟金装饰线
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .background(SalonColors.Gold)
        )

        if (member == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(26.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Badge,
                        contentDescription = null,
                        tint = SalonColors.TextMuted,
                        modifier = Modifier.size(44.dp)
                    )
                    Text("请选择一位会员", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextSub)
                    Text("选中后在此展示余额、次卡与完整电话", fontSize = 13.sp, color = SalonColors.TextMuted)
                }
            }
            return
        }

        val passMap = remember(memberPasses) { memberPasses.associateBy { it.templateId } }
        val extraPasses = remember(memberPasses, templates) {
            val tplIds = templates.map { it.id }.toSet()
            memberPasses.filter { it.templateId !in tplIds && it.remainCount > 0 }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 姓名 + 编辑按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(SalonColors.Slate),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = SalonRepository.avatarChar(member),
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = SalonColors.GoldBright
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("会员姓名", fontSize = 11.5.sp, color = SalonColors.TextMuted)
                        Text(
                            text = SalonRepository.displayName(member),
                            fontSize = 23.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = SalonColors.TextMain,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .frostedGlass(RoundedCornerShape(10.dp), elevation = 3.dp)
                        .clickable { onEditProfile(member) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "编辑资料",
                        tint = SalonColors.Slate,
                        modifier = Modifier.size(15.dp)
                    )
                    Text("编辑资料", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate)
                }
            }

            // 2. 完整电话号码（不隐藏中间数字）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SalonColors.BgWarmTint)
                    .border(1.dp, SalonColors.BorderWarm, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Phone,
                        contentDescription = null,
                        tint = SalonColors.GoldDark,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("完整电话", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SalonColors.TextSub)
                }
                Text(
                    text = SalonRepository.displayPhone(member.phone),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = if (member.phone.isBlank()) SalonColors.TextMuted else SalonColors.TextMain
                )
            }

            // 3. 储值余额卡
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF2D4860), Color(0xFF1F3447))
                        )
                    )
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "当前储值余额",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xCCFFFFFF)
                    )
                    Text(
                        text = "全店通用 · 可购次卡",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SalonColors.GoldBright
                    )
                }
                Text(
                    text = SalonRepository.formatYuanFixed(member.balanceCents),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }

            // 4. 名下永久次卡明细
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("名下永久次卡", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                    Text("全部次卡永久有效", fontSize = 12.sp, color = SalonColors.TextMuted)
                }

                templates.forEach { tpl ->
                    val pass = passMap[tpl.id]
                    val remain = pass?.remainCount ?: 0
                    val total = pass?.totalCount ?: tpl.totalCount
                    val active = remain > 0

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) SalonColors.GoldBg else SalonColors.BgWarmTint)
                            .border(
                                1.dp,
                                if (active) SalonColors.GoldBorder else SalonColors.BorderSoft,
                                RoundedCornerShape(14.dp)
                            )
                            .padding(horizontal = 15.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = tpl.name,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) SalonColors.TextMain else SalonColors.TextSub
                            )
                            Text(
                                text = "${SalonRepository.formatYuan(tpl.priceCents)} / ${tpl.totalCount} 次",
                                fontSize = 11.5.sp,
                                color = SalonColors.TextMuted
                            )
                        }
                        if (active) {
                            Text(
                                text = "剩 $remain / $total 次",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF7B571A)
                            )
                        } else {
                            Text(
                                text = if (pass != null) "已用完 (0 次)" else "未办理",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SalonColors.TextMuted
                            )
                        }
                    }
                }

                extraPasses.forEach { pass ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SalonColors.GoldBg)
                            .border(1.dp, SalonColors.GoldBorder, RoundedCornerShape(14.dp))
                            .padding(horizontal = 15.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(pass.cardName, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                        Text(
                            text = "剩 ${pass.remainCount} / ${pass.totalCount} 次",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF7B571A)
                        )
                    }
                }
            }

            // 5. 待领洗发水赠品（如有）
            if (pendingGifts.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SalonColors.GoldBg)
                        .border(1.dp, SalonColors.GoldBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "待领取满充赠品",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = SalonColors.GoldDark
                    )
                    pendingGifts.forEach { gift ->
                        Text(
                            text = "• ${gift.giftName} × ${gift.count}",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF6B4D18)
                        )
                    }
                }
            }

            // 6. 建档与最近更新日期
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "建档时间：${dateFmt.format(Date(member.createdAt))}",
                    fontSize = 12.sp,
                    color = SalonColors.TextMuted
                )
                Text(
                    text = "最近消费/更新：${dateFmt.format(Date(member.updatedAt))}",
                    fontSize = 12.sp,
                    color = SalonColors.TextMuted
                )
            }
        }

        // 底部固定动作：前往收银台记账 + 删除会员
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .frostedGlassSlate(RoundedCornerShape(14.dp))
                    .clickable { onGoToCashier(member) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "前往收银台记账 / 充值",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(SalonColors.CoralBg)
                    .border(1.dp, SalonColors.Coral.copy(alpha = 0.35f), RoundedCornerShape(13.dp))
                    .clickable { onRequestDelete(member) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "删除会员",
                    tint = SalonColors.Coral,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "删除此会员",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SalonColors.Coral
                )
            }
        }
    }
}

/** 删除会员二次确认弹窗 */
@Composable
private fun DeleteMemberConfirmDialog(
    member: MemberEntity,
    totalRemainPasses: Int,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(430.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFAFCFAF5))
                .border(1.dp, Color.White, RoundedCornerShape(24.dp))
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(5.dp).background(SalonColors.Coral))
            Column(
                modifier = Modifier.padding(26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = SalonColors.Coral,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = "确认删除会员档案？",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = SalonColors.TextMain
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SalonColors.CoralBg)
                        .border(1.dp, SalonColors.Coral.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "${SalonRepository.displayName(member)} · ${SalonRepository.displayPhone(member.phone)}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = SalonColors.TextMain
                    )
                    Text(
                        text = "当前储值余额：${SalonRepository.formatYuanFixed(member.balanceCents)} · 剩余次卡：$totalRemainPasses 次",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SalonColors.Coral
                    )
                }

                Text(
                    text = "确认删除后，将从本地数据库永久删除该会员的档案、储值余额、永久次卡、待领赠品及交易流水，且不可撤销（如需找回仅可通过历史备份恢复）。",
                    fontSize = 13.sp,
                    color = SalonColors.TextSub,
                    lineHeight = 20.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .frostedGlass(RoundedCornerShape(13.dp))
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("取消", fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(SalonColors.Coral)
                            .clickable { onConfirmDelete() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("确认永久删除", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}

/** 编辑会员姓名与手机号弹窗 */
@Composable
private fun EditMemberProfileDialog(
    member: MemberEntity,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String, onError: (String) -> Unit) -> Unit
) {
    var name by remember(member) { mutableStateOf(member.name) }
    var phone by remember(member) { mutableStateOf(member.phone) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(440.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFAFCFAF5))
                .border(1.dp, Color.White, RoundedCornerShape(24.dp))
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(5.dp).background(SalonColors.Gold))
            Column(
                modifier = Modifier.padding(26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "编辑会员姓名与手机号",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = SalonColors.TextMain
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMsg = null
                    },
                    label = { Text("顾客姓名（与手机号至少填一项）") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = phone,
                    onValueChange = {
                        phone = it.filter { ch -> ch.isDigit() }.take(11)
                        errorMsg = null
                    },
                    label = { Text("完整手机号（选填，修改后自动同步尾号快查）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                errorMsg?.let { msg ->
                    Text(
                        text = msg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SalonColors.Coral
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .frostedGlass(RoundedCornerShape(13.dp))
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("取消", fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .frostedGlassSlate(RoundedCornerShape(13.dp))
                            .clickable {
                                onSave(name, phone) { err -> errorMsg = err }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("保存修改", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}
