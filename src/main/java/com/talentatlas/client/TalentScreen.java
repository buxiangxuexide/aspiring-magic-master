package com.talentatlas.client;

import com.talentatlas.data.Requirement;
import com.talentatlas.data.TalentDataset;
import com.talentatlas.data.TalentEffect;
import com.talentatlas.data.TalentFormatException;
import com.talentatlas.data.TalentJson;
import com.talentatlas.data.TalentNode;
import com.talentatlas.data.TalentTree;
import com.talentatlas.data.TalentTrigger;
import com.talentatlas.data.TalentValidator;
import com.talentatlas.network.ModNetwork;
import static com.talentatlas.i18n.L10n.tr;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One immediate-mode screen powers both the player talent tree view and the
 * permission-gated author editor. All layout lives in a fixed 960x540 virtual
 * canvas that is scaled to fit the current window.
 */
public final class TalentScreen extends Screen {
    // ---- virtual canvas and layout ------------------------------------------------------------
    private static final int VW = 960;
    private static final int VH = 540;
    private static final int GRID = 92;
    private static final int NODE_R = 29;

    private static final int VIEW_X = 16;
    private static final int VIEW_Y = 54;
    private static final int VIEW_W = 928;
    private static final int VIEW_H = 474;
    private static final int VIEW_BOTTOM = VIEW_Y + VIEW_H;

    // Floating pages strip below the header; it overlays the full-size canvas.
    private static final int PAGES_X = 16;
    private static final int PAGES_Y = 58;
    private static final int PAGES_W = 928;
    private static final int PAGES_H = 64;
    private static final int PAGE_CARD_W = 112;
    private static final int PAGE_GAP = 6;
    private static final int PAGE_NEW_W = 88;
    private static final int PAGE_ARROW_RESERVE = 52;

    // Full-width bottom drawer for details and the author editor.
    private static final int DETAIL_X = 16;
    private static final int DETAIL_W = 928;
    private static final int DETAIL_BOTTOM = VIEW_BOTTOM;
    private static final int DETAIL_EDIT_H = 270;
    private static final int DETAIL_PLAYER_H = 206;

    private static final int EDIT_COL1_X = DETAIL_X + 12;
    private static final int EDIT_COL1_W = 272;
    private static final int EDIT_COL2_X = 318;
    private static final int EDIT_COL2_W = 280;
    private static final int EDIT_COL3_X = 620;
    private static final int EDIT_COL3_W = 312;

    private static final int PLAYER_DETAILS_X = 296;
    private static final int PLAYER_DETAILS_W = 310;

    private static final int ACQ_W = 600;
    private static final int ACQ_H = 340;
    private static final int ACQ_X = (VW - ACQ_W) / 2;
    private static final int ACQ_Y = 76;

    private static final int TRIG_W = 800;
    private static final int TRIG_H = 484;
    private static final int TRIG_X = (VW - TRIG_W) / 2;
    private static final int TRIG_Y = 28;
    private static final int TRIG_CARD_H = 58;

    // ---- palette ------------------------------------------------------------------------------
    private static final int C_PANEL = 0xEA14101F;
    private static final int C_PANEL_BORDER = 0xFF332A4A;
    private static final int C_TEXT = 0xFFF1EBFF;
    private static final int C_MUTED = 0xFFA79BC2;
    private static final int C_DIM = 0xFF736A8E;
    private static final int C_ACCENT = 0xFFB79BFF;
    private static final int C_ACCENT_DEEP = 0xFF6C56B8;
    private static final int C_GOLD = 0xFFF0B45C;
    private static final int C_CYAN = 0xFF7FDEFF;
    private static final int C_GREEN = 0xFF8BE7AB;
    private static final int C_RED = 0xFFFF8496;

    private static final int STYLE_PRIMARY = 0;
    private static final int STYLE_GHOST = 1;
    private static final int STYLE_GOLD = 2;
    private static final int STYLE_DANGER = 3;
    private static final int STYLE_DISABLED = 4;

    private static final Map<String, ItemStack> ICON_CACHE = new HashMap<>();
    private static final String PICKER_SEARCH_FIELD = "picker.search";
    private static final String JSON_EDITOR_FIELD = "modal.effects";

    // ---- state --------------------------------------------------------------------------------
    private final boolean startEditing;
    private boolean initialized = false;
    private float uiScale = 1f;
    private float uiOffX = 0f;
    private float uiOffY = 0f;

    /** Working copy. In player mode this mirrors TalentClientState.dataset. */
    private TalentDataset dataset = new TalentDataset();
    private boolean editMode = false;
    private boolean dirty = false;
    private String treeId = null;
    private String nodeId = null;

    private float panX = 0f;
    private float panY = 0f;
    private float zoom = 1f;
    /** While the pointer drags the canvas or a node, render the heavy shape edges faster. */
    private boolean fastRendering = false;

    private boolean panning = false;
    private float panLastX;
    private float panLastY;

    private boolean draggingNode = false;
    private String dragNodeId = null;
    private double dragStartNodeX;
    private double dragStartNodeY;
    private float dragMouseStartX;
    private float dragMouseStartY;

    private boolean linkMode = false;
    private String linkSourceId = null;
    private String contextMenuNodeId = null;
    private float contextMenuX;
    private float contextMenuY;

    private boolean resetArmed = false;
    private String deleteArmedFor = null;
    private boolean savePending = false;

    private String focused = null;
    private String editText = "";
    private String editOriginal = "";
    private int cursor = 0;
    private int selAnchor = 0;

    private int sidebarScroll = 0;
    private boolean pagesOpen = false;
    private boolean detailOpen = false;
    private int detailScroll = 0;
    private int detailMaxScroll = 0;
    private int detailContentHeight = 0;
    private boolean scrollToNewEffect = false;
    private boolean acquiredOpen = false;
    private int acquiredScroll = 0;
    private int acquiredMaxScroll = 0;
    /** When non-null, only hit targets inside [top, bottom] are registered while drawing. */
    private int[] hitClip = null;

    // ---- modal / picker state ----------------------------------------------------------------
    private String pickerMode = null; // "icon", "attribute"
    private String pickerIconTarget = null; // "node.icon" or "tree.icon"
    private int pickerEffectIndex = -1;
    private List<PickEntry> pickerAll = new ArrayList<>();
    private List<PickEntry> pickerFiltered = new ArrayList<>();
    private List<PickEntry> pickerInventory = new ArrayList<>();
    private String pickerQuery = "";
    private String pickerFilterCache = null;
    private int pickerPage = 0;
    private boolean shapePickerOpen = false;
    private boolean effectChooserOpen = false;
    private boolean jsonEditorOpen = false;
    /** "effects" or "triggers"; raw trigger JSON returns to the trigger editor when closed. */
    private String jsonEditorTarget = "effects";
    private String jsonError = null;
    private int jsonScroll = 0;
    private int lastJsonCursor = -1;
    private int jsonTextX, jsonTextY, jsonTextW, jsonTextH;

    /** null = closed, "points" = current page's point rules, "node" = current node's trigger prerequisites. */
    private String triggerEditorMode = null;
    private boolean triggerTypeChooserOpen = false;
    private int triggerScroll = 0;
    private int triggerMaxScroll = 0;

    private String notice = null;
    private int noticeColor = C_TEXT;
    private long noticeUntil = 0L;

    private final LinkedHashMap<String, Hit> hits = new LinkedHashMap<>();

    public TalentScreen(boolean startEditing) {
        super(Component.literal("天赋星图"));
        this.startEditing = startEditing;
    }

    // ===========================================================================================
    // Lifecycle
    // ===========================================================================================

    @Override
    protected void init() {
        uiScale = Math.max(0.1f, Math.min(this.width / (float) VW, this.height / (float) VH));
        uiOffX = (this.width - VW * uiScale) / 2f;
        uiOffY = (this.height - VH * uiScale) / 2f;
        if (!initialized) {
            initialized = true;
            dataset = TalentJson.copy(TalentClientState.dataset);
            ensureSelection(true);
            if (startEditing && TalentClientState.canEdit) enterEditMode();
            if (!TalentClientState.errors.isEmpty()) {
                setNotice(TalentClientState.errors.get(0).resolve(), C_RED, 9000);
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void ensureSelection(boolean fit) {
        if (dataset.trees.isEmpty()) {
            treeId = null;
            nodeId = null;
            if (fit) fitView();
            return;
        }
        TalentTree tree = dataset.findTree(treeId);
        boolean changed = false;
        if (tree == null) {
            treeId = dataset.trees.get(0).id;
            nodeId = null;
            changed = true;
            tree = dataset.trees.get(0);
        }
        if (nodeId != null && tree.findNode(nodeId) == null) nodeId = null;
        if (changed || fit) fitView();
    }

    private TalentTree curTree() {
        return dataset.findTree(treeId);
    }

    private TalentNode curNode() {
        TalentTree tree = curTree();
        return tree == null ? null : tree.findNode(nodeId);
    }

    /** Applies a dataset pushed by the server without destroying in-progress editor work. */
    public void onServerSync() {
        if (editMode) {
            // Keep an open trigger editor's local draft (and any unapplied raw JSON text)
            // untouched while gameplay events or another save refresh the client snapshot.
            if (triggerEditorMode != null || triggerTypeChooserOpen
                    || (jsonEditorOpen && "triggers".equals(jsonEditorTarget))) {
                return;
            }
            if (!dirty) {
                dataset = TalentJson.copy(TalentClientState.dataset);
                ensureSelection(false);
                TalentTree tree = curTree();
                if (linkSourceId != null && (tree == null || tree.findNode(linkSourceId) == null)) {
                    linkMode = false;
                    linkSourceId = null;
                }
                if (deleteArmedFor != null && (tree == null || tree.findNode(deleteArmedFor) == null)) {
                    deleteArmedFor = null;
                }
            }
            return;
        }
        TalentTree old = treeId == null ? null : dataset.findTree(treeId);
        int oldCount = old == null ? -1 : old.talents.size();
        String previousTree = treeId;
        dataset = TalentJson.copy(TalentClientState.dataset);
        ensureSelection(false);
        boolean treeChanged = !java.util.Objects.equals(previousTree, treeId);
        TalentTree now = curTree();
        if (treeChanged || (oldCount <= 0 && now != null && !now.talents.isEmpty())) {
            fitView();
        }
    }

    public void onFeedback(int kind, boolean ok, String message) {
        String text = message == null ? "" : message;
        if (kind == ModNetwork.KIND_SAVE) {
            savePending = false;
            if (ok) {
                dirty = false;
                deleteArmedFor = null;
                setNotice(text.isEmpty() ? tr("保存成功") : text, C_GREEN, 5000);
            } else {
                setNotice(text.isEmpty() ? tr("保存失败") : text, C_RED, 10000);
            }
        } else if (kind == ModNetwork.KIND_LEARN) {
            setNotice(text, ok ? C_GREEN : C_RED, ok ? 3000 : 4500);
        } else if (kind == ModNetwork.KIND_RESET) {
            resetArmed = false;
            setNotice(text, ok ? C_GREEN : C_RED, 4000);
        } else {
            setNotice(text, ok ? C_GREEN : C_RED, 4000);
        }
    }

    private void setNotice(String text, int color) {
        setNotice(text, color, 4200);
    }

    private void setNotice(String text, int color, long durationMs) {
        if (text == null || text.isBlank()) return;
        this.notice = text;
        this.noticeColor = color;
        this.noticeUntil = Util.getMillis() + durationMs;
    }

    private void enterEditMode() {
        if (!TalentClientState.canEdit) {
            setNotice(tr("没有权限：只有单人房主或管理员（OP 2 级）可以进入作者编辑模式"), C_RED, 4500);
            return;
        }
        clearEditFocus();
        pagesOpen = false;
        acquiredOpen = false;
        detailOpen = true;
        detailScroll = 0;
        dataset = TalentJson.copy(TalentClientState.dataset);
        dirty = false;
        savePending = false;
        editMode = true;
        resetArmed = false;
        deleteArmedFor = null;
        linkMode = false;
        linkSourceId = null;
        contextMenuNodeId = null;
        shapePickerOpen = false;
        sidebarScroll = 0;
        clearTriggerEditorState();
        if (dataset.trees.isEmpty()) {
            addNewTree(false);
            setNotice(tr("已创建空白天赋页。请填写页名称，然后在画布空白处右键创建天赋；完成后点「保存」。"), C_ACCENT, 6500);
        } else {
            ensureSelection(false);
            nodeId = null;
            fitView();
            setNotice(tr("作者编辑模式：右键空白画布创建天赋，右键节点管理前置，「保存」写入存档数据包 talentatlas_editor"), C_ACCENT, 6000);
        }
        if (!TalentClientState.errors.isEmpty()) {
            setNotice(TalentClientState.errors.get(0).resolve(), C_RED, 9000);
        }
    }

    private void discardEdit() {
        boolean hadUnsaved = dirty;
        clearEditFocus();
        editMode = false;
        dirty = false;
        savePending = false;
        linkMode = false;
        linkSourceId = null;
        contextMenuNodeId = null;
        shapePickerOpen = false;
        clearTriggerEditorState();
        deleteArmedFor = null;
        acquiredOpen = false;
        resetArmed = false;
        dataset = TalentJson.copy(TalentClientState.dataset);
        ensureSelection(false);
        fitView();
        setNotice(hadUnsaved ? tr("已退出作者编辑，未保存的修改已丢弃") : tr("已退出作者编辑"), C_MUTED, 3200);
    }

    private void addNewTree(boolean announce) {
        int n = 1;
            while (dataset.findTree("talentatlas:tree_" + n) != null) n++;
            TalentTree tree = new TalentTree();
            tree.id = "talentatlas:tree_" + n;
        tree.name = tr("新天赋页");
        tree.icon = "minecraft:enchanted_book";
        tree.description = "";
        dataset.trees.add(tree);
        treeId = tree.id;
        nodeId = null;
        pagesOpen = false;
        dirty = true;
        linkMode = false;
        linkSourceId = null;
        contextMenuNodeId = null;
        shapePickerOpen = false;
        deleteArmedFor = null;
        panX = 0f;
        panY = 0f;
        zoom = 1f;
        sidebarScroll = pagesMaxScroll();
        if (announce) setNotice(tr("已新建空白天赋页。请填写页名称，然后在画布空白处右键创建天赋。"), C_ACCENT, 4200);
    }

    private void fitView() {
        TalentTree tree = curTree();
        if (tree == null || tree.talents.isEmpty()) {
            panX = 0f;
            panY = 0f;
            zoom = 1f;
            return;
        }
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (TalentNode node : tree.talents) {
            minX = Math.min(minX, node.x);
            maxX = Math.max(maxX, node.x);
            minY = Math.min(minY, node.y);
            maxY = Math.max(maxY, node.y);
        }
        float contentW = (float) Math.max(1, (maxX - minX)) * GRID + NODE_R * 3.4f;
        float contentH = (float) Math.max(1, (maxY - minY)) * GRID + NODE_R * 3.4f;
        float availW = viewW() - 64f;
        float availH;
        float centerY = VIEW_Y + VIEW_H / 2f;
        if (detailOpen) {
            int top = VIEW_Y + 16;
            int bottom = detailTop() - 12;
            availH = Math.max(80f, bottom - top);
            centerY = (top + bottom) / 2f;
        } else {
            availH = VIEW_H - 64f;
        }
        zoom = clamp(Math.min(availW / contentW, availH / contentH), 0.35f, 1.15f);
        panX = -(float) ((minX + maxX) / 2.0) * GRID * zoom;
        panY = centerY - (VIEW_Y + VIEW_H / 2f) - (float) ((minY + maxY) / 2.0) * GRID * zoom;
    }

    private void zoomAt(float mx, float my, float newZoom) {
        newZoom = clamp(newZoom, 0.35f, 2.2f);
        float cx = viewX() + viewW() / 2f;
        float cy = VIEW_Y + VIEW_H / 2f;
        float wx = (mx - cx - panX) / zoom;
        float wy = (my - cy - panY) / zoom;
        zoom = newZoom;
        panX = mx - cx - wx * zoom;
        panY = my - cy - wy * zoom;
    }

    // ===========================================================================================
    // Input
    // ===========================================================================================

    private float vx(double sx) {
        return (float) ((sx - uiOffX) / uiScale);
    }

    private float vy(double sy) {
        return (float) ((sy - uiOffY) / uiScale);
    }

    private static boolean in(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** The canvas always uses the full window; floating panels never resize it. */
    private int viewX() {
        return VIEW_X;
    }

    private int viewW() {
        return VIEW_W;
    }

    private int detailHeight() {
        return editMode ? DETAIL_EDIT_H : DETAIL_PLAYER_H;
    }

    private int detailTop() {
        return DETAIL_BOTTOM - detailHeight();
    }

    private int detailContentTop() {
        return detailTop() + 36;
    }

    private int detailContentBottom() {
        return DETAIL_BOTTOM - 10;
    }

    private int pagesRightButtonWidth() {
        return editMode ? PAGE_NEW_W + 12 : 0;
    }

    private int pagesCapacity(boolean overflow) {
        int area = PAGES_W - 20 - pagesRightButtonWidth() - (overflow ? PAGE_ARROW_RESERVE : 0);
        return Math.max(1, (area + PAGE_GAP) / (PAGE_CARD_W + PAGE_GAP));
    }

    private int pagesVisibleCount() {
        int base = pagesCapacity(false);
        return dataset.trees.size() > base ? pagesCapacity(true) : base;
    }

    private int pagesMaxScroll() {
        return Math.max(0, dataset.trees.size() - pagesVisibleCount());
    }

    private boolean hitAllowed(int x, int y, int w, int h) {
        return hitClip == null || (y + h > hitClip[0] && y < hitClip[1]);
    }

    private String findHit(float mx, float my) {
        List<Map.Entry<String, Hit>> list = new ArrayList<>(hits.entrySet());
        for (int i = list.size() - 1; i >= 0; i--) {
            Hit h = list.get(i).getValue();
            if (in(mx, my, h.x, h.y, h.w, h.h)) return list.get(i).getKey();
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 && button != 1) return false;
        float mx = vx(mouseX);
        float my = vy(mouseY);
        if (mx < 0 || my < 0 || mx > VW || my > VH) return false;

        if (button == 1) return handleRightClick(mx, my);

        String hit = findHit(mx, my);
        if (jsonEditorOpen) {
            if (hit == null) return true;
            if (hit.equals("field:" + JSON_EDITOR_FIELD)) {
                placeJsonCursor(mx, my);
                return true;
            }
            if (hit.startsWith("json:")) {
                handleAction(hit, false, mx, my);
                return true;
            }
            return true;
        }
        if (triggerTypeChooserOpen) {
            if (hit != null && hit.startsWith("trigtype:")) {
                handleAction(hit, false, mx, my);
            } else {
                triggerTypeChooserOpen = false;
            }
            return true;
        }
        if (triggerEditorMode != null) {
            if (hit != null && hit.startsWith("field:")) {
                String key = hit.substring("field:".length());
                if (key.equals(focused)) return true;
                finishEdit();
                startEdit(key);
                return true;
            }
            finishEdit();
            if (hit != null) handleAction(hit, false, mx, my);
            return true;
        }
        if (acquiredOpen) {
            if (hit != null && hit.startsWith("acquired:")) {
                handleAction(hit, false, mx, my);
            } else {
                acquiredOpen = false;
            }
            return true;
        }
        if (contextMenuNodeId != null) {
            if (hit != null && hit.startsWith("ctx:")) {
                handleAction(hit, false, mx, my);
            } else {
                contextMenuNodeId = null;
            }
            return true;
        }
        if (hit != null && hit.startsWith("field:")) {
            String key = hit.substring("field:".length());
            if (key.equals(focused)) return true;
            finishEdit();
            startEdit(key);
            return true;
        }

        finishEdit();
        boolean wasResetArmed = resetArmed;
        resetArmed = false;
        if (hit != null) {
            handleAction(hit, wasResetArmed, mx, my);
            return true;
        }

        if (in(mx, my, viewX(), VIEW_Y, viewW(), VIEW_H) && curTree() != null) {
            panning = true;
            panLastX = mx;
            panLastY = my;
            deleteArmedFor = null;
        }
        return true;
    }

    /** Right-click on blank canvas creates a node; right-click on an existing node opens its menu. */
    private boolean handleRightClick(float mx, float my) {
        if (jsonEditorOpen) return true;
        if (triggerTypeChooserOpen) {
            triggerTypeChooserOpen = false;
            return true;
        }
        if (triggerEditorMode != null) {
            finishEdit();
            closeTriggerEditor();
            return true;
        }
        if (acquiredOpen) {
            acquiredOpen = false;
            return true;
        }
        if (pickerMode != null) {
            closePicker();
            return true;
        }
        if (shapePickerOpen) {
            shapePickerOpen = false;
            return true;
        }
        if (effectChooserOpen) {
            effectChooserOpen = false;
            return true;
        }
        if (contextMenuNodeId != null) {
            contextMenuNodeId = null;
            return true;
        }
        if (!editMode) return false;
        if (linkMode) {
            cancelLinkMode();
            return true;
        }

        String hit = findHit(mx, my);
        if (hit != null) {
            if (hit.startsWith("node:")) openNodeContextMenu(hit, mx, my);
            return true;
        }
        if (!in(mx, my, viewX(), VIEW_Y, viewW(), VIEW_H) || curTree() == null) return false;

        finishEdit();
        boolean wasOpen = detailOpen;
        if (!detailOpen) {
            detailOpen = true;
            detailScroll = 0;
        }
        if (addNewNodeAt(mx, my)) {
            // If the snapped cell would be covered by the newly opened bottom drawer,
            // pan the canvas up just enough to keep the new, selected node visible.
            TalentNode created = curNode();
            if (created != null) {
                float limit = detailTop() - NODE_R * zoom - 38f;
                float ny = nodeY(created);
                if (ny > limit) panY -= ny - limit;
            }
        } else if (!wasOpen) {
            detailOpen = false;
        }
        return true;
    }

    private void openNodeContextMenu(String hit, float mx, float my) {
        if (!hit.startsWith("node:")) return;
        String rest = hit.substring("node:".length());
        int sep = rest.lastIndexOf(':');
        if (sep <= 0) return;
        String tId = rest.substring(0, sep);
        String nId = rest.substring(sep + 1);
        if (!tId.equals(treeId)) return;
        TalentTree tree = curTree();
        TalentNode node = tree == null ? null : tree.findNode(nId);
        if (node == null) return;

        finishEdit();
        boolean changed = !nId.equals(nodeId);
        if (!detailOpen) {
            detailOpen = true;
            fitView();
        }
        nodeId = nId;
        if (changed) {
            detailScroll = 0;
            scrollToNewEffect = false;
        }
        deleteArmedFor = null;
        draggingNode = false;
        dragNodeId = null;
        panning = false;
        contextMenuNodeId = nId;
        contextMenuX = clamp(mx, 6, VW - 132);
        contextMenuY = clamp(my, 6, VH - 64);
    }

    private void cancelLinkMode() {
        linkMode = false;
        linkSourceId = null;
        setNotice(tr("已结束连接模式。"), C_MUTED, 2600);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button != 0 && button != 1) return false;
        boolean wasDragging = draggingNode || panning;
        draggingNode = false;
        dragNodeId = null;
        panning = false;
        return wasDragging || in(vx(mouseX), vy(mouseY), 0, 0, VW, VH);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button != 0) return false;
        float mx = vx(mouseX);
        float my = vy(mouseY);
        if (draggingNode && editMode && dragNodeId != null) {
            TalentTree tree = curTree();
            TalentNode node = tree == null ? null : tree.findNode(dragNodeId);
            if (node != null) {
                double nx = snapCoord(dragStartNodeX + (mx - dragMouseStartX) / (GRID * zoom));
                double ny = snapCoord(dragStartNodeY + (my - dragMouseStartY) / (GRID * zoom));
                if (nx != node.x || ny != node.y) {
                    if (occupied(tree, node, nx, ny)) return true;
                    node.x = nx;
                    node.y = ny;
                    dirty = true;
                }
            }
            return true;
        }
        if (panning) {
            panX += mx - panLastX;
            panY += my - panLastY;
            panLastX = mx;
            panLastY = my;
            return true;
        }
        return false;
    }

    private static double snapCoord(double value) {
        return Math.max(-100000.0, Math.min(100000.0, Math.rint(value)));
    }

    private static boolean occupied(TalentTree tree, TalentNode self, double x, double y) {
        for (TalentNode other : tree.talents) {
            if (other == self) continue;
            if (other.x == x && other.y == y) return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        float mx = vx(mouseX);
        float my = vy(mouseY);
        if (pickerMode != null) {
            ensurePickerFilter();
            int pages = pickerPageCount();
            pickerPage = clampInt(pickerPage + (delta > 0 ? -1 : 1), 0, Math.max(0, pages - 1));
            return true;
        }
        if (jsonEditorOpen) {
            jsonScroll = Math.max(0, jsonScroll + (delta > 0 ? -4 : 4));
            return true;
        }
        if (triggerTypeChooserOpen) return true;
        if (triggerEditorMode != null) {
            triggerScroll = clampInt(triggerScroll + (delta > 0 ? -28 : 28), 0, Math.max(0, triggerMaxScroll));
            return true;
        }
        if (effectChooserOpen) return true;
        if (acquiredOpen) {
            acquiredScroll = clampInt(acquiredScroll + (delta > 0 ? -28 : 28), 0, Math.max(0, acquiredMaxScroll));
            return true;
        }
        if (focused != null) finishEdit();
        if (detailOpen && in(mx, my, DETAIL_X, detailTop(), DETAIL_W, detailHeight())) {
            if (editMode && curNode() != null) {
                int listTop = detailContentTop() + 24;
                int listBottom = detailContentBottom();
                if (in(mx, my, EDIT_COL3_X, listTop, EDIT_COL3_W, listBottom - listTop)) {
                    detailScroll = clampInt(detailScroll + (delta > 0 ? -28 : 28), 0, Math.max(0, detailMaxScroll));
                }
            } else if (!editMode && curNode() != null) {
                int listTop = detailContentTop();
                int listBottom = detailContentBottom();
                if (in(mx, my, PLAYER_DETAILS_X, listTop, PLAYER_DETAILS_W, listBottom - listTop)) {
                    detailScroll = clampInt(detailScroll + (delta > 0 ? -24 : 24), 0, Math.max(0, detailMaxScroll));
                }
            }
            return true;
        }
        if (pagesOpen && in(mx, my, PAGES_X, PAGES_Y, PAGES_W, PAGES_H)) {
            int maxScroll = pagesMaxScroll();
            if (maxScroll > 0) sidebarScroll = clampInt(sidebarScroll - (int) Math.signum(delta), 0, maxScroll);
            return true;
        }
        if (in(mx, my, viewX(), VIEW_Y, viewW(), VIEW_H) && curTree() != null) {
            zoomAt(mx, my, zoom * (delta > 0 ? 1.12f : 1f / 1.12f));
            return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (focused == null) return false;
        if (Character.isISOControl(codePoint)) return false;
        insertText(String.valueOf(codePoint));
        return true;
    }

    private void insertText(String text) {
        if (text == null || text.isEmpty()) return;
        int a = Math.min(cursor, selAnchor);
        int b = Math.max(cursor, selAnchor);
        editText = editText.substring(0, a) + text + editText.substring(b);
        cursor = a + text.length();
        selAnchor = cursor;
    }

    private void deleteSelectionOrBefore() {
        int a = Math.min(cursor, selAnchor);
        int b = Math.max(cursor, selAnchor);
        if (a != b) {
            editText = editText.substring(0, a) + editText.substring(b);
            cursor = a;
            selAnchor = a;
            return;
        }
        if (cursor > 0) {
            editText = editText.substring(0, cursor - 1) + editText.substring(cursor);
            cursor--;
            selAnchor = cursor;
        }
    }

    private void deleteSelectionOrAfter() {
        int a = Math.min(cursor, selAnchor);
        int b = Math.max(cursor, selAnchor);
        if (a != b) {
            editText = editText.substring(0, a) + editText.substring(b);
            cursor = a;
            selAnchor = a;
            return;
        }
        if (cursor < editText.length()) {
            editText = editText.substring(0, cursor) + editText.substring(cursor + 1);
        }
    }

    private void moveCursor(int target, boolean extendSelection) {
        if (target < 0) target = 0;
        if (target > editText.length()) target = editText.length();
        cursor = target;
        if (!extendSelection) selAnchor = cursor;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (focused != null) {
            boolean ctrl = hasControlDown();
            boolean jsonField = JSON_EDITOR_FIELD.equals(focused);
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                if (jsonField) {
                    closeJsonEditor(false);
                    return true;
                }
                if (PICKER_SEARCH_FIELD.equals(focused)) {
                    closePicker();
                    return true;
                }
                focused = null;
                editText = "";
                return true;
            }
            if (PICKER_SEARCH_FIELD.equals(focused)) {
                if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                    pickerQuery = editText;
                    pickerFilterCache = null;
                    return true;
                }
            }
            if (jsonField) {
                if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
                        && ctrl) {
                    applyJsonEditor();
                    return true;
                }
                if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                    insertText("\n");
                    return true;
                }
                if (keyCode == GLFW.GLFW_KEY_TAB) {
                    insertText("  ");
                    return true;
                }
                if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN) {
                    moveJsonCursor(keyCode == GLFW.GLFW_KEY_UP ? -1 : 1, hasShiftDown());
                    return true;
                }
                if (keyCode == GLFW.GLFW_KEY_HOME || keyCode == GLFW.GLFW_KEY_END) {
                    jsonLineEdge(keyCode == GLFW.GLFW_KEY_HOME, hasShiftDown());
                    return true;
                }
                if (ctrl && keyCode == GLFW.GLFW_KEY_S) {
                    applyJsonEditor();
                    return true;
                }
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                if (tryCommit()) {
                    focused = null;
                    editText = "";
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_TAB) {
                if (tryCommit()) {
                    focused = null;
                    editText = "";
                }
                return true;
            }
            if (ctrl && keyCode == GLFW.GLFW_KEY_A) {
                selAnchor = 0;
                cursor = editText.length();
                return true;
            }
            if (ctrl && keyCode == GLFW.GLFW_KEY_C) {
                if (iHaveSelection()) Minecraft.getInstance().keyboardHandler.setClipboard(selectedText());
                return true;
            }
            if (ctrl && keyCode == GLFW.GLFW_KEY_X) {
                if (iHaveSelection()) {
                    Minecraft.getInstance().keyboardHandler.setClipboard(selectedText());
                    insertText("");
                }
                return true;
            }
            if (ctrl && keyCode == GLFW.GLFW_KEY_V) {
                String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                if (clip != null) {
                    if (jsonField) {
                        clip = clip.replace("\r\n", "\n").replace('\r', '\n');
                    } else {
                        clip = clip.replace('\r', ' ').replace('\n', ' ').replace("\t", " ");
                    }
                    insertText(clip);
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                deleteSelectionOrBefore();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_DELETE) {
                deleteSelectionOrAfter();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_LEFT) {
                if (!hasShiftDown() && iHaveSelection() && cursor == Math.max(cursor, selAnchor)) {
                    cursor = Math.min(cursor, selAnchor);
                    selAnchor = cursor;
                } else {
                    moveCursor(cursor - 1, hasShiftDown());
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_RIGHT) {
                if (!hasShiftDown() && iHaveSelection() && cursor == Math.min(cursor, selAnchor)) {
                    cursor = Math.max(cursor, selAnchor);
                    selAnchor = cursor;
                } else {
                    moveCursor(cursor + 1, hasShiftDown());
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_HOME) {
                moveCursor(0, hasShiftDown());
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_END) {
                moveCursor(editText.length(), hasShiftDown());
                return true;
            }
            return true;
        }

        if (jsonEditorOpen) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) closeJsonEditor(false);
            return true;
        }
        if (triggerTypeChooserOpen) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) triggerTypeChooserOpen = false;
            return true;
        }
        if (triggerEditorMode != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                finishEdit();
                closeTriggerEditor();
            }
            return true;
        }
        if (pickerMode != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) closePicker();
            return true;
        }
        if (shapePickerOpen) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) shapePickerOpen = false;
            return true;
        }
        if (effectChooserOpen) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) effectChooserOpen = false;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (acquiredOpen) {
                acquiredOpen = false;
                return true;
            }
            if (contextMenuNodeId != null) {
                contextMenuNodeId = null;
                return true;
            }
            if (linkMode) {
                cancelLinkMode();
                return true;
            }
            if (editMode) {
                if (dirty) {
                    setNotice(tr("有未保存的修改：请先点「保存」，或点「放弃」退出编辑。"), C_GOLD, 4500);
                } else {
                    discardEdit();
                }
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private boolean iHaveSelection() {
        return selAnchor != cursor;
    }

    private String selectedText() {
        int a = Math.min(cursor, selAnchor);
        int b = Math.max(cursor, selAnchor);
        return editText.substring(a, b);
    }

    // ===========================================================================================
    // Editor fields
    // ===========================================================================================

    private boolean isEditField(String key) {
        return key.startsWith("tree.") || key.startsWith("node.") || key.startsWith("trig.");
    }

    private String getFieldValue(String key) {
        if (key.equals(PICKER_SEARCH_FIELD)) return pickerQuery;
        if (key.startsWith("trig.")) return triggerFieldValue(key);
        if (key.startsWith("eff.")) {
            TalentNode node = curNode();
            return node == null ? "" : effectFieldValue(node, key);
        }
        if (key.startsWith("tree.")) {
            TalentTree tree = curTree();
            if (tree == null) return "";
            return switch (key) {
                case "tree.name" -> nvl(tree.name);
                case "tree.icon" -> nvl(tree.icon);
                case "tree.desc" -> nvl(tree.description);
                default -> "";
            };
        }
        if (key.startsWith("node.")) {
            TalentNode node = curNode();
            if (node == null) return "";
            return switch (key) {
                case "node.name" -> nvl(node.name);
                case "node.icon" -> nvl(node.icon);
                case "node.texture" -> nvl(node.texture);
                case "node.cost" -> Integer.toString(node.cost);
                case "node.maxRank" -> Integer.toString(node.maxRank);
                case "node.x" -> numberText(node.x);
                case "node.y" -> numberText(node.y);
                case "node.effectDesc" -> nvl(node.effectDescription);
                case "node.desc0" -> node.description.size() > 0 ? nvl(node.description.get(0)) : "";
                case "node.desc1" -> node.description.size() > 1 ? nvl(node.description.get(1)) : "";
                case "node.desc2" -> node.description.size() > 2 ? nvl(node.description.get(2)) : "";
                default -> "";
            };
        }
        return "";
    }

    private String effectFieldValue(TalentNode node, String key) {
        String[] parts = key.split("\\.");
        if (parts.length != 3) return "";
        int index;
        try {
            index = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return "";
        }
        if (index < 0 || index >= node.effects.size()) return "";
        TalentEffect effect = node.effects.get(index);
        return switch (parts[2]) {
            case "amount" -> numberText(effect.number("amount", 0));
            case "perRank" -> numberText(effect.number("per_rank", 0));
            case "tag" -> effect.str("tag", "");
            case "command" -> effect.str("command", "");
            case "revoke" -> effect.str("revoke_command", "");
            default -> "";
        };
    }

    private TalentTrigger triggerFieldAt(String key) {
        String[] parts = key.split("\\.");
        if (parts.length != 3 || !"trig".equals(parts[0])) return null;
        int index;
        try {
            index = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return null;
        }
        List<TalentTrigger> triggers = triggerEditorList();
        if (triggers == null || index < 0 || index >= triggers.size()) return null;
        return triggers.get(index);
    }

    private String triggerFieldValue(String key) {
        TalentTrigger trigger = triggerFieldAt(key);
        if (trigger == null) return "";
        String part = key.substring(key.lastIndexOf('.') + 1);
        return switch (part) {
            case "target" -> trigger.usesTarget() && !trigger.targetIsAny() ? trigger.normalizedTarget() : "";
            case "count" -> Integer.toString(trigger.count);
            case "points" -> Integer.toString(trigger.points);
            default -> "";
        };
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    private void startEdit(String key) {
        focused = key;
        editText = getFieldValue(key);
        editOriginal = editText;
        cursor = editText.length();
        selAnchor = cursor;
    }

    private void clearEditFocus() {
        focused = null;
        editText = "";
        editOriginal = "";
        cursor = 0;
        selAnchor = 0;
    }

    /** Commits the focused field if valid; on failure the previous value is restored and a notice shown. */
    private boolean finishEdit() {
        if (focused == null) return true;
        boolean ok = tryCommit();
        clearEditFocus();
        return ok;
    }

    private boolean tryCommit() {
        if (focused == null) return true;
        String key = focused;
        String text = editText;
        try {
            applyField(key, text);
            if (!text.equals(editOriginal)) dirty = true;
            return true;
        } catch (IllegalArgumentException e) {
            setNotice(tr("无法应用：%s", e.getMessage()), C_RED, 4500);
            return false;
        } catch (TalentFormatException e) {
            setNotice(tr("无法应用：%s", e.phrase.resolve()), C_RED, 4500);
            return false;
        }
    }

    private void applyField(String key, String text) throws TalentFormatException {
        if (key.equals(PICKER_SEARCH_FIELD)) {
            pickerQuery = text;
            pickerFilterCache = null;
            return;
        }
        if (key.startsWith("trig.")) {
            applyTriggerField(key, text);
            return;
        }
        if (key.startsWith("tree.")) {
            TalentTree tree = curTree();
            if (tree == null) throw new IllegalArgumentException(tr("当前没有天赋页"));
            switch (key) {
                case "tree.name" -> tree.name = text.trim();
                case "tree.icon" -> tree.icon = text.trim();
                case "tree.desc" -> tree.description = text;
                default -> throw new IllegalArgumentException(tr("未知字段 %s", key));
            }
            return;
        }
        TalentNode node = curNode();
        if (node == null) throw new IllegalArgumentException(tr("当前没有选中的天赋"));
        if (key.startsWith("eff.")) {
            applyEffectField(node, key, text);
            return;
        }
        switch (key) {
            case "node.name" -> node.name = text.trim();
            case "node.icon" -> node.icon = text.trim();
            case "node.texture" -> node.texture = text.trim();
            case "node.cost" -> node.cost = parseIntIn(text, tr("消耗"), 0, 1_000_000);
            case "node.maxRank" -> node.maxRank = parseIntIn(text, tr("最大等级"), 1, 512);
            case "node.x" -> node.x = parseIntIn(text, tr("X 坐标"), -100000, 100000);
            case "node.y" -> node.y = parseIntIn(text, tr("Y 坐标"), -100000, 100000);
            case "node.effectDesc" -> node.effectDescription = text;
            case "node.desc0", "node.desc1", "node.desc2" -> {
                int index = key.equals("node.desc1") ? 1 : key.equals("node.desc2") ? 2 : 0;
                List<String> lines = new ArrayList<>(node.description);
                while (lines.size() < 3) lines.add("");
                lines.set(index, text);
                while (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) lines.remove(lines.size() - 1);
                node.description = lines;
            }
            default -> throw new IllegalArgumentException(tr("未知字段 %s", key));
        }
    }

    private void applyEffectField(TalentNode node, String key, String text) {
        String[] parts = key.split("\\.");
        if (parts.length != 3) throw new IllegalArgumentException(tr("未知字段 %s", key));
        int index;
        try {
            index = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(tr("未知字段 %s", key));
        }
        if (index < 0 || index >= node.effects.size()) throw new IllegalArgumentException(tr("当前没有该效果"));
        TalentEffect effect = node.effects.get(index);
        switch (parts[2]) {
            case "amount" -> effect.raw.addProperty("amount",
                    parseDoubleIn(text, tr("数值"), -1_000_000_000d, 1_000_000_000d));
            case "perRank" -> effect.raw.addProperty("per_rank",
                    parseDoubleIn(text, tr("每级"), -1_000_000_000d, 1_000_000_000d));
            case "tag" -> effect.raw.addProperty("tag", text.trim());
            case "command" -> effect.raw.addProperty("command", text.trim());
            case "revoke" -> {
                String value = text.trim();
                if (value.isEmpty()) effect.raw.remove("revoke_command");
                else effect.raw.addProperty("revoke_command", value);
            }
            default -> throw new IllegalArgumentException(tr("未知字段 %s", key));
        }
    }

    private void applyTriggerField(String key, String text) {
        String[] parts = key.split("\\.");
        if (parts.length != 3 || !"trig".equals(parts[0])) {
            throw new IllegalArgumentException(tr("未知字段 %s", key));
        }
        int index;
        try {
            index = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(tr("未知字段 %s", key));
        }
        List<TalentTrigger> triggers = triggerEditorList();
        if (triggers == null || index < 0 || index >= triggers.size()) {
            throw new IllegalArgumentException(tr("当前没有该触发器"));
        }
        TalentTrigger trigger = triggers.get(index);
        switch (parts[2]) {
            case "target" -> {
                if (!trigger.usesTarget()) return;
                String normalized = TalentJson.normalizeTriggerTarget(trigger.type, text);
                if (TalentTrigger.targetIsTag(normalized)) {
                    if (!TalentTrigger.supportsTagTarget(trigger.type)) {
                        throw new IllegalArgumentException(tr("该触发器类型不支持 #标签目标"));
                    }
                    if (!TalentTrigger.isValidTagTarget(normalized)) {
                        throw new IllegalArgumentException(tr("标签目标必须是合法的标签 ID，例如 #minecraft:logs"));
                    }
                } else if (!TalentTrigger.ANY.equals(normalized) && ResourceLocation.tryParse(normalized) == null) {
                    throw new IllegalArgumentException(tr("目标必须是合法的资源 ID，或留空表示任意"));
                }
                trigger.target = normalized;
            }
            case "count" -> {
                if (trigger.isAdvancement()) {
                    if (!"1".equals(text.trim())) {
                        throw new IllegalArgumentException(tr("成就触发器不需要次数（固定为 1）"));
                    }
                    trigger.count = 1;
                } else {
                    trigger.count = parseIntIn(text, triggerCountLabel(trigger), 1, 1_000_000);
                }
            }
            case "points" -> {
                if (!"points".equals(triggerEditorMode)) {
                    throw new IllegalArgumentException(tr("未知字段 %s", key));
                }
                trigger.points = parseIntIn(text, tr("奖励点数"), 1, 1_000_000);
            }
            default -> throw new IllegalArgumentException(tr("未知字段 %s", key));
        }
    }

    private static double parseDoubleIn(String text, String label, double min, double max) {
        double value;
        try {
            value = Double.parseDouble(text.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(tr("%s 必须是数字", label));
        }
        if (!Double.isFinite(value) || value < min || value > max) {
            throw new IllegalArgumentException(tr("%s 必须在 %s–%s 之间", label, numberText(min), numberText(max)));
        }
        return value;
    }

    private static String numberText(double value) {
        if (!Double.isFinite(value)) return "0";
        if (value == Math.rint(value) && Math.abs(value) < 1_000_000_000_000d) {
            return Long.toString((long) value);
        }
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private static int parseIntIn(String text, String label, int min, int max) {
        int value;
        try {
            value = Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(tr("%s 必须是整数", label));
        }
        if (value < min || value > max) throw new IllegalArgumentException(tr("%s 必须在 %s–%s 之间", label, min, max));
        return value;
    }

    // ===========================================================================================
    // Actions
    // ===========================================================================================

    private void handleAction(String id, boolean wasResetArmed, float mx, float my) {
        if (id.equals("toggle_pages")) {
            pagesOpen = !pagesOpen;
            sidebarScroll = clampInt(sidebarScroll, 0, pagesMaxScroll());
            return;
        }
        if (id.equals("toggle_detail") || id.equals("close_detail")) {
            detailOpen = !detailOpen;
            if (detailOpen) detailScroll = 0;
            fitView();
            return;
        }
        if (id.equals("toggle_acquired")) {
            acquiredOpen = !acquiredOpen;
            if (acquiredOpen) {
                acquiredScroll = 0;
                pagesOpen = false;
                contextMenuNodeId = null;
            }
            return;
        }
        if (id.equals("acquired:bg")) {
            return;
        }
        if (id.equals("acquired:close")) {
            acquiredOpen = false;
            return;
        }
        if (id.equals("pages_bg") || id.equals("detail_bg")) {
            return;
        }
        if (id.equals("pages_prev") || id.equals("pages_next")) {
            int maxScroll = pagesMaxScroll();
            sidebarScroll = clampInt(sidebarScroll + (id.equals("pages_next") ? 1 : -1), 0, maxScroll);
            return;
        }
        if (id.equals("modal_bg")) {
            if (pickerMode != null) closePicker();
            else if (shapePickerOpen) shapePickerOpen = false;
            else if (effectChooserOpen) effectChooserOpen = false;
            else if (triggerTypeChooserOpen) triggerTypeChooserOpen = false;
            else if (triggerEditorMode != null) closeTriggerEditor();
            return;
        }
        if (id.equals("ctx:bg") || id.equals("ctx:close")) {
            return;
        }
        if (id.equals("ctx:link")) {
            String sourceId = contextMenuNodeId;
            contextMenuNodeId = null;
            if (!editMode || sourceId == null) return;
            TalentTree tree = curTree();
            if (tree == null || tree.findNode(sourceId) == null) return;
            nodeId = sourceId;
            linkMode = true;
            linkSourceId = sourceId;
            deleteArmedFor = null;
            draggingNode = false;
            dragNodeId = null;
            setNotice(tr("连接模式：请依次点选「%s」的前置节点，可多选；再次点击源节点、右键或 Esc 结束。",
                    nodeName(sourceId)), C_CYAN, 5000);
            return;
        }
        if (id.equals("pickerclose")) {
            closePicker();
            return;
        }
        if (id.equals("chooserclose")) {
            effectChooserOpen = false;
            return;
        }
        if (id.equals("picker_prev") || id.equals("picker_next")) {
            ensurePickerFilter();
            int pages = pickerPageCount();
            pickerPage = clampInt(pickerPage + (id.equals("picker_next") ? 1 : -1), 0, Math.max(0, pages - 1));
            focusPickerSearch();
            return;
        }
        if (id.startsWith("pickres:")) {
            int index;
            try {
                index = Integer.parseInt(id.substring("pickres:".length()));
            } catch (NumberFormatException e) {
                return;
            }
            choosePickerResult(index);
            return;
        }
        if (id.equals("pick_shape_node")) {
            openShapePicker();
            return;
        }
        if (id.equals("shapeclose")) {
            shapePickerOpen = false;
            return;
        }
        if (id.startsWith("shapepick:")) {
            String shape = id.substring("shapepick:".length());
            if (!TalentNode.SHAPES.contains(shape)) return;
            TalentNode node = curNode();
            if (node != null) {
                node.shape = shape;
                dirty = true;
                setNotice(tr("天赋图形已切换为「%s」。", shapeLabel(shape)), C_GREEN, 2600);
            }
            shapePickerOpen = false;
            return;
        }
        if (id.equals("pick_icon_node")) {
            openIconPicker("node.icon");
            return;
        }
        if (id.equals("pick_icon_tree")) {
            openIconPicker("tree.icon");
            return;
        }
        if (id.startsWith("pick_attribute:")) {
            int index;
            try {
                index = Integer.parseInt(id.substring("pick_attribute:".length()));
            } catch (NumberFormatException e) {
                return;
            }
            openAttributePicker(index);
            return;
        }
        if (id.equals("edit_effects_json")) {
            openJsonEditor();
            return;
        }
        if (id.equals("open_point_rules")) {
            if (editMode && curTree() != null) openTriggerEditor("points");
            return;
        }
        if (id.equals("edit_trigger_requires")) {
            if (editMode && curNode() != null) openTriggerEditor("node");
            return;
        }
        if (id.equals("toggle_require_mode")) {
            if (!editMode) return;
            TalentNode node = curNode();
            if (node == null) return;
            boolean any = !node.requireModeIsAny();
            node.requireMode = any ? TalentNode.REQUIRE_MODE_ANY : TalentNode.REQUIRE_MODE_ALL;
            dirty = true;
            setNotice(any ? tr("普通前置组合已切换为「任意一个」。") : tr("普通前置组合已切换为「全部满足」。"),
                    C_GREEN, 2600);
            return;
        }
        if (id.equals("trig:bg") || id.equals("trigtype:bg")) {
            return;
        }
        if (id.equals("trig:mode")) {
            if (!"node".equals(triggerEditorMode)) return;
            TalentNode node = curNode();
            if (node == null) return;
            boolean any = !node.triggerModeIsAny();
            node.triggerMode = any ? TalentNode.TRIGGER_MODE_ANY : TalentNode.TRIGGER_MODE_ALL;
            dirty = true;
            setNotice(any ? tr("触发前置组合已切换为「任意一个」。") : tr("触发前置组合已切换为「全部满足」。"),
                    C_GREEN, 2600);
            return;
        }
        if (id.equals("trig:add")) {
            triggerTypeChooserOpen = true;
            return;
        }
        if (id.equals("trigtypeclose")) {
            triggerTypeChooserOpen = false;
            return;
        }
        if (id.startsWith("trig:addtype:")) {
            String type = id.substring("trig:addtype:".length());
            addTriggerFromChooser(type);
            return;
        }
        if (id.startsWith("trigtype:")) {
            addTriggerFromChooser(id.substring("trigtype:".length()));
            return;
        }
        if (id.startsWith("trig:delete:")) {
            int index;
            try {
                index = Integer.parseInt(id.substring("trig:delete:".length()));
            } catch (NumberFormatException e) {
                return;
            }
            List<TalentTrigger> triggers = triggerEditorList();
            if (triggers == null || index < 0 || index >= triggers.size()) return;
            triggers.remove(index);
            dirty = true;
            setNotice(tr("已移除触发器。"), C_MUTED, 2500);
            return;
        }
        if (id.equals("trig:json")) {
            openTriggersJsonEditor();
            return;
        }
        if (id.equals("trig:close") || id.equals("trig:done")) {
            closeTriggerEditor();
            return;
        }
        if (id.equals("add_effect")) {
            effectChooserOpen = true;
            return;
        }
        if (id.startsWith("fxadd:")) {
            addEffectTemplate(id.substring("fxadd:".length()));
            effectChooserOpen = false;
            return;
        }
        if (id.startsWith("delete_effect:")) {
            int index;
            try {
                index = Integer.parseInt(id.substring("delete_effect:".length()));
            } catch (NumberFormatException e) {
                return;
            }
            TalentNode node = curNode();
            if (node == null || index < 0 || index >= node.effects.size()) return;
            node.effects.remove(index);
            dirty = true;
            setNotice(tr("已移除效果。"), C_MUTED, 2500);
            return;
        }
        if (id.startsWith("effop:")) {
            String[] parts = id.split(":");
            if (parts.length != 3) return;
            int index;
            try {
                index = Integer.parseInt(parts[1]);
            } catch (NumberFormatException e) {
                return;
            }
            TalentNode node = curNode();
            if (node == null || index < 0 || index >= node.effects.size()) return;
            String op = parts[2];
            if (!op.equals("add") && !op.equals("multiply_base") && !op.equals("multiply_total")) return;
            node.effects.get(index).raw.addProperty("operation", op);
            dirty = true;
            return;
        }
        if (id.equals("json:apply")) {
            applyJsonEditor();
            return;
        }
        if (id.equals("json:cancel")) {
            closeJsonEditor(false);
            return;
        }
        if (id.equals("close")) {
            if (editMode && dirty) {
                setNotice(tr("有未保存的修改：请先点「保存」，或点「放弃」退出编辑后再关闭。"), C_GOLD, 4500);
            } else {
                onClose();
            }
            return;
        }
        if (id.equals("reset")) {
            if (TalentClientState.totalSpent() > 0 || TalentClientState.totalRanks() > 0) {
                if (wasResetArmed) {
                    resetArmed = false;
                    ModNetwork.sendToServer(new ModNetwork.ResetPayload());
                    setNotice(tr("正在重置全部天赋…"), C_ACCENT, 2500);
                } else {
                    resetArmed = true;
                    setNotice(tr("再次点击「确认重置」：清空全部已学天赋并返还 %s 点", TalentClientState.totalSpent()), C_GOLD, 5000);
                }
            }
            return;
        }
        if (id.startsWith("enter_edit")) {
            enterEditMode();
            return;
        }
        if (id.equals("new_tree")) {
            if (editMode) {
                addNewTree(true);
            }
            return;
        }
        if (id.startsWith("tree:")) {
            String id2 = id.substring("tree:".length());
            if (dataset.findTree(id2) != null) {
                treeId = id2;
                nodeId = null;
                linkMode = false;
                linkSourceId = null;
                contextMenuNodeId = null;
                deleteArmedFor = null;
                pagesOpen = false;
                detailScroll = 0;
                fitView();
            }
            return;
        }
        if (id.startsWith("node:")) {
            handleNodeClick(id.substring("node:".length()), mx, my);
            return;
        }
        if (id.equals("save")) {
            doSave();
            return;
        }
        if (id.equals("discard")) {
            discardEdit();
            return;
        }
        if (id.equals("delete_node")) {
            deleteSelectedNode();
            return;
        }
        if (id.equals("fit")) {
            fitView();
            return;
        }
        if (id.equals("zoom_in")) {
            zoomAt(viewX() + viewW() / 2f, VIEW_Y + VIEW_H / 2f, zoom * 1.15f);
            return;
        }
        if (id.equals("zoom_out")) {
            zoomAt(viewX() + viewW() / 2f, VIEW_Y + VIEW_H / 2f, zoom / 1.15f);
            return;
        }
        if (id.equals("learn")) {
            if (treeId != null && nodeId != null && !editMode) {
                ModNetwork.sendToServer(new ModNetwork.LearnPayload(treeId, nodeId));
            }
            return;
        }
        if (id.startsWith("fx_")) {
            addEffectTemplate(id.substring(3));
        }
    }

    private String nodeName(String id) {
        TalentTree tree = curTree();
        TalentNode node = tree == null ? null : tree.findNode(id);
        if (node == null) return id;
        return loc(node.name == null || node.name.isBlank() ? node.id : node.name);
    }

    /** Resolves data-pack text through the client language; unknown keys fall back to the literal string. */
    private static String loc(String text) {
        if (text == null || text.isEmpty()) return "";
        return Language.getInstance().getOrDefault(text, text);
    }

    private void handleNodeClick(String rest, float mx, float my) {
        int sep = rest.lastIndexOf(':');
        if (sep <= 0) return;
        String tId = rest.substring(0, sep);
        String nId = rest.substring(sep + 1);
        if (!tId.equals(treeId)) return;
        TalentTree tree = curTree();
        TalentNode node = tree == null ? null : tree.findNode(nId);
        if (node == null) return;

        if (editMode && linkMode) {
            if (linkSourceId == null) {
                linkSourceId = node.id;
                nodeId = linkSourceId;
                deleteArmedFor = null;
                setNotice(tr("已选择子天赋「%s」。请点击它的前置节点；再点一次源节点、右键或 Esc 结束。", nodeName(node.id)), C_CYAN, 5000);
                return;
            }
            if (linkSourceId.equals(node.id)) {
                cancelLinkMode();
                return;
            }
            TalentNode source = tree.findNode(linkSourceId);
            if (source == null) {
                linkSourceId = null;
                return;
            }
            Requirement existing = source.requirementFor(node.id);
            if (existing != null) {
                source.requires.remove(existing);
                dirty = true;
                setNotice(tr("已移除前置：%s", nodeName(node.id)), C_MUTED, 2500);
            } else {
                source.requires.add(new Requirement(node.id, 1));
                dirty = true;
                setNotice(tr("已添加前置：「%s」→「%s」（可继续点选别的节点）", nodeName(node.id), nodeName(source.id)), C_CYAN, 3200);
            }
            nodeId = source.id;
            deleteArmedFor = null;
            return;
        }

        boolean nodeChanged = !nId.equals(nodeId);
        boolean openedDetail = false;
        if (!detailOpen) {
            detailOpen = true;
            openedDetail = true;
            fitView();
        }
        nodeId = nId;
        if (nodeChanged) {
            detailScroll = 0;
            scrollToNewEffect = false;
        }
        deleteArmedFor = null;
        if (editMode) {
            // The click that expands a collapsed editor only opens the panel; starting
            // a drag in the old view geometry would make the node jump.
            if (openedDetail) return;
            draggingNode = true;
            dragNodeId = node.id;
            dragStartNodeX = node.x;
            dragStartNodeY = node.y;
            dragMouseStartX = mx;
            dragMouseStartY = my;
        }
    }

    /** Creates a node on the nearest free coarse-grid cell to the pointer. */
    private boolean addNewNodeAt(float mx, float my) {
        TalentTree tree = curTree();
        if (tree == null) return false;
        if (!editMode) return false;
        double gx = snapCoord((mx - (viewX() + viewW() / 2f) - panX) / (GRID * zoom));
        double gy = snapCoord((my - (VIEW_Y + VIEW_H / 2f) - panY) / (GRID * zoom));
        for (TalentNode other : tree.talents) {
            if (other.x == gx && other.y == gy) {
                setNotice(tr("这个网格位置已有天赋，请换个空白位置。"), C_GOLD, 3200);
                return false;
            }
        }
        int n = 1;
        while (tree.findNode("talent_" + n) != null) n++;
        TalentNode node = new TalentNode();
        node.id = "talent_" + n;
        node.name = tr("新天赋");
        node.icon = "minecraft:enchanted_book";
        node.shape = "circle";
        node.x = gx;
        node.y = gy;
        node.cost = 1;
        node.maxRank = 1;
        tree.talents.add(node);
        nodeId = node.id;
        deleteArmedFor = null;
        linkMode = false;
        linkSourceId = null;
        contextMenuNodeId = null;
        draggingNode = false;
        dragNodeId = null;
        detailScroll = 0;
        scrollToNewEffect = false;
        dirty = true;
        setNotice(tr("已新建天赋「%s」：请在下方编辑浮窗填写名称、图形、图标与效果，然后保存。", node.id), C_ACCENT, 4200);
        return true;
    }

    private void deleteSelectedNode() {
        TalentTree tree = curTree();
        TalentNode node = curNode();
        if (tree == null || node == null) return;
        if (!node.id.equals(deleteArmedFor)) {
            deleteArmedFor = node.id;
            setNotice(tr("再点一次「确认删除」：从当前编辑稿中移除「%s」（点击保存后才写入文件）", nodeName(node.id)), C_GOLD, 5000);
            return;
        }
        String removedId = node.id;
        String removedName = nodeName(removedId);
        tree.talents.removeIf(n -> n.id.equals(removedId));
        for (TalentNode other : tree.talents) {
            other.requires.removeIf(req -> req.id.equals(removedId));
            if (other.blockedBy != null) other.blockedBy.removeIf(req -> req.id.equals(removedId));
        }
        nodeId = null;
        deleteArmedFor = null;
        linkMode = false;
        linkSourceId = null;
        contextMenuNodeId = null;
        dirty = true;
        setNotice(tr("已从编辑稿中删除「%s」及其相关前置引用（保存后生效）", removedName), C_GOLD, 4000);
    }

    private void addEffectTemplate(String kind) {
        TalentNode node = curNode();
        if (node == null || !editMode) return;
        TalentEffect template;
        try {
            template = switch (kind) {
                case "attr" -> TalentJson.parseEffects("[{\"type\":\"attribute\",\"attribute\":\"minecraft:generic.max_health\",\"amount\":10,\"per_rank\":0,\"operation\":\"add\"}]").get(0);
                case "tag" -> TalentJson.parseEffects("[{\"type\":\"tag\",\"tag\":\"talentatlas:example\"}]").get(0);
                case "cmd" -> TalentJson.parseEffects("[{\"type\":\"command\",\"command\":\"say %player% unlocked a talent\"}]").get(0);
                default -> null;
            };
        } catch (TalentFormatException e) {
            template = null;
        }
        if (template == null) return;
        node.effects.add(template);
        dirty = true;
        deleteArmedFor = null;
        scrollToNewEffect = true;
        setNotice(tr("已添加效果，请在下方填写参数与数值。"), C_ACCENT, 4200);
    }

    private void doSave() {
        if (!TalentClientState.canEdit) {
            setNotice(tr("没有权限保存天赋数据"), C_RED, 3500);
            return;
        }
        if (savePending) return;
        if (focused != null) finishEdit();
        if (dataset.trees.isEmpty()) {
            setNotice(tr("至少需要一个天赋页才能保存"), C_RED, 3500);
            return;
        }
        TalentValidator.Validation validation = TalentValidator.validate(dataset, true);
        if (!validation.ok()) {
            setNotice(tr("有 %s 个错误需要先修正：%s", validation.errors.size(), validation.summaryLocalized(2)), C_RED, 9000);
            return;
        }
        savePending = true;
        ModNetwork.sendToServer(new ModNetwork.SavePayload(TalentJson.toJson(dataset)));
        setNotice(tr("正在保存到存档数据包 talentatlas_editor …"), C_ACCENT, 8000);
    }

    // ===========================================================================================
    // Rendering — entry + helpers
    // ===========================================================================================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Draw in strict painter's order: later modal panels must cover text drawn underneath them.
        drawScreen(g, mouseX, mouseY, partialTick);
    }

    private void drawScreen(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        fastRendering = panning || draggingNode;
        // A flat black backdrop avoids visible flicker between idle and fast-drag frames.
        g.fill(0, 0, this.width, this.height, 0xFF000000);
        float mx = vx(mouseX);
        float my = vy(mouseY);

        g.pose().pushPose();
        g.pose().translate(uiOffX, uiOffY, 0);
        g.pose().scale(uiScale, uiScale, 1f);

        if (anyModalOpen()) {
            // Modal content is the only clickable thing while it is visible.
            hits.clear();
            drawModal(g, mx, my);
        } else if (acquiredOpen) {
            // This is an independent floating window, not the node-detail drawer.
            hits.clear();
            drawAcquiredWindow(g, mx, my);
        } else {
            drawHeader(g, mx, my);
            drawViewport(g, mx, my);
            if (pagesOpen) drawPagesWindow(g, mx, my);
            if (detailOpen) drawDetailPanel(g, mx, my);
            drawNotice(g);
            if (contextMenuNodeId != null) drawContextMenu(g, mx, my);
        }

        g.pose().popPose();
    }

    private void drawHeader(GuiGraphics g, float mx, float my) {
        actionButton(g, mx, my, "toggle_pages", 16, 14, 92, 28,
                tr("天赋页") + (pagesOpen ? "  ▾" : "  ▸"),
                pagesOpen ? STYLE_CYAN_ACTIVE : STYLE_GHOST, true);
        drawZoomControls(g, mx, my, 212, 17);
        if (editMode) {
            actionButton(g, mx, my, "toggle_detail", 320, 14, 88, 28,
                    tr("作者编辑") + (detailOpen ? "  ▾" : "  ▸"),
                    detailOpen ? STYLE_CYAN_ACTIVE : STYLE_GHOST, true);
        } else if (TalentClientState.canEdit) {
            actionButton(g, mx, my, "enter_edit_header", 320, 14, 88, 28,
                    tr("作者编辑"), STYLE_GHOST, true);
        }
        int acquiredX = editMode || TalentClientState.canEdit ? 414 : 320;
        actionButton(g, mx, my, "toggle_acquired", acquiredX, 14, 118, 28,
                tr("已获得天赋") + (acquiredOpen ? "  ▾" : "  ▸"),
                acquiredOpen ? STYLE_CYAN_ACTIVE : STYLE_GHOST, true);
        if (editMode) {
            actionButton(g, mx, my, "open_point_rules", 538, 14, 86, 28,
                    tr("点数获取"), STYLE_GHOST, curTree() != null);
        }
        if (TalentClientState.totalSpent() > 0 || TalentClientState.totalRanks() > 0) {
            actionButton(g, mx, my, "reset", 632, 15, 72, 26,
                    resetArmed ? tr("确认重置") : tr("重置天赋"),
                    resetArmed ? STYLE_DANGER : STYLE_GHOST, true);
        }
        drawPointsChip(g, 712, 12, 198, 32);
        actionButton(g, mx, my, "close", 918, 14, 26, 28, "×", STYLE_GHOST, true);
    }

    private void drawPointsChip(GuiGraphics g, int x, int y, int w, int h) {
        TalentTree tree = curTree();
        int points = tree == null ? 0 : TalentClientState.points(tree.id);
        int border = points > 0 ? 0xFF6F562D : C_PANEL_BORDER;
        box(g, x, y, w, h, 8, 0xF2141024, border);
        drawGem(g, x + 15, y + h / 2, 6, points > 0 ? C_GOLD : C_DIM);
        g.drawString(font, tr("本页可用天赋点"), x + 29, y + 11, C_MUTED, false);
        String value = Integer.toString(points);
        g.drawString(font, value, x + w - 12 - font.width(value), y + 11,
                points > 0 ? C_GOLD : C_TEXT, true);
    }

    private boolean actionButton(GuiGraphics g, float mx, float my, String id, int x, int y, int w, int h,
                                 String label, int style, boolean enabled) {
        boolean hover = enabled && in(mx, my, x, y, w, h);
        int fill, border, text;
        boolean shadow = true;
        switch (enabled ? style : STYLE_DISABLED) {
            case STYLE_PRIMARY -> {
                fill = hover ? 0xFF745DD0 : 0xFF5B45A8;
                border = hover ? 0xFFD6C5FF : C_ACCENT;
                text = 0xFFFFFFFF;
            }
            case STYLE_GOLD -> {
                fill = hover ? 0xFFF7C170 : 0xFFD99A44;
                border = 0xFFFFD996;
                text = 0xFF1C1306;
                shadow = false;
            }
            case STYLE_DANGER -> {
                fill = hover ? 0xFF4A2232 : 0xFF321825;
                border = hover ? 0xFFFF9EAE : 0xFF6F3344;
                text = 0xFFFFA3B0;
            }
            case STYLE_CYAN_ACTIVE -> {
                fill = hover ? 0xFF1E4B61 : 0xFF173A4D;
                border = C_CYAN;
                text = 0xFFDDF6FF;
            }
            case STYLE_DISABLED -> {
                fill = 0xFF1B1726;
                border = 0xFF302A42;
                text = 0xFF756C8A;
            }
            default -> {
                fill = hover ? 0xFF29213F : 0xCC1B162C;
                border = hover ? 0xFF8770CE : 0xFF3C3358;
                text = 0xFFE4DBFF;
            }
        }
        box(g, x, y, w, h, 5, fill, border);
        int tw = font.width(label);
        g.drawString(font, label, x + (w - tw) / 2, y + (h - 8) / 2, text, shadow);
        if (enabled && hitAllowed(x, y, w, h)) hits.put(id, new Hit(x, y, w, h));
        return hover;
    }

    private void drawNotice(GuiGraphics g) {
        if (notice == null || Util.getMillis() > noticeUntil) return;
        int maxW = 560;
        List<String> lines = wrapLines(notice, maxW);
        if (lines.size() > 3) {
            lines = new ArrayList<>(lines.subList(0, 3));
            lines.set(2, trimToWidth(lines.get(2) + "…", maxW));
        }
        int w = 0;
        for (String line : lines) w = Math.max(w, font.width(line));
        w += 24;
        int h = lines.size() * 10 + 10;
        int x = (VW - w) / 2;
        int y = 58;
        box(g, x, y, w, h, 7, 0xF40D0A16, noticeColor);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), x + 12, y + 6 + i * 10, noticeColor, false);
        }
    }

    // ===========================================================================================
    // Rendering — modal overlays (search pickers, effect chooser, raw JSON window)
    // ===========================================================================================

    private boolean anyModalOpen() {
        return pickerMode != null || shapePickerOpen || effectChooserOpen || jsonEditorOpen
                || triggerEditorMode != null || triggerTypeChooserOpen;
    }

    private void drawModal(GuiGraphics g, float mx, float my) {
        hits.put("modal_bg", new Hit(0, 0, VW, VH));
        g.fill(0, 0, VW, VH, 0xB3000000);
        if (pickerMode != null) drawPickerModal(g, mx, my);
        else if (shapePickerOpen) drawShapePicker(g, mx, my);
        else if (jsonEditorOpen) drawJsonEditor(g, mx, my);
        else if (effectChooserOpen) drawEffectChooser(g, mx, my);
        else if (triggerTypeChooserOpen) {
            // The type chooser is a separate overlay; do not draw the underlying editor
            // (especially its empty-state text) where it would overlap the chooser.
            drawTriggerTypeChooser(g, mx, my);
        } else if (triggerEditorMode != null) {
            drawTriggerEditor(g, mx, my);
        }
    }

    private void drawPickerModal(GuiGraphics g, float mx, float my) {
        int x = 160, y = 44, w = 640, h = 456;
        box(g, x, y, w, h, 10, 0xFF14101F, 0xFF5D4B95);
        String title;
        String subtitle;
        String q = effectivePickerQuery();
        if ("icon".equals(pickerMode)) {
            title = tr("选择图标");
            subtitle = q.isEmpty()
                    ? tr("物品栏中的物品 — 输入关键字可搜索全部物品")
                    : tr("搜索全部物品（按名称或 ID）");
        } else {
            title = tr("选择属性");
            subtitle = tr("整合包中的全部属性 · 可搜索名称或 ID");
        }
        g.drawString(font, title, x + 16, y + 10, C_GOLD, true);
        g.drawString(font, trimToWidth(subtitle, w - 60), x + 16, y + 26, C_DIM, false);
        actionButton(g, mx, my, "pickerclose", x + w - 30, y + 8, 20, 18, "×", STYLE_GHOST, true);
        drawField(g, mx, my, PICKER_SEARCH_FIELD, x + 14, y + 40, w - 28, 20);

        ensurePickerFilter();
        int pages = pickerPageCount();
        pickerPage = clampInt(pickerPage, 0, Math.max(0, pages - 1));
        int total = pickerFiltered.size();
        int start = pickerPage * PICKER_PAGE_SIZE;
        int end = Math.min(total, start + PICKER_PAGE_SIZE);
        int resultTop = y + 70;
        int rowH = 33;
        int colW = (w - 28 - 8) / 2;
        String current = pickerCurrentId();
        for (int i = start; i < end; i++) {
            int slot = i - start;
            int col = slot % 2;
            int row = slot / 2;
            int cellX = x + 14 + col * (colW + 8);
            int cellY = resultTop + row * rowH;
            if (cellY + rowH > resultTop + 10 * rowH) break;
            PickEntry e = pickerFiltered.get(i);
            boolean hover = in(mx, my, cellX, cellY, colW, rowH - 2);
            boolean selected = e.id.equals(current);
            box(g, cellX, cellY, colW, rowH - 2, 4, hover ? 0xFF2A2350 : 0x66130F1F,
                    selected ? C_ACCENT : 0x00000000);
            if ("icon".equals(pickerMode)) drawItemIcon(g, e.id, cellX + 16, cellY + 15, 16);
            else drawGem(g, cellX + 16, cellY + 15, 5, e.related ? C_CYAN : C_ACCENT);
            g.drawString(font, trimToWidth(e.name, colW - 36), cellX + 30, cellY + 4,
                    selected ? C_GOLD : C_TEXT, false);
            g.drawString(font, trimToWidth(e.id, colW - 36), cellX + 30, cellY + 15, C_DIM, false);
            hits.put("pickres:" + i, new Hit(cellX, cellY, colW, rowH - 2));
        }
        if (total == 0) {
            String empty = ("icon".equals(pickerMode) && q.isEmpty())
                    ? tr("你的物品栏里没有可用物品，请输入关键字搜索全部物品。")
                    : tr("没有匹配的结果。");
            g.drawCenteredString(font, empty, x + w / 2, resultTop + 70, C_MUTED);
        }
        String paging = tr("第 %s / %s 页 · 共 %s 项", pickerPage + 1, pages, total);
        g.drawString(font, paging, x + 16, y + h - 25, C_DIM, false);
        int bw = 58;
        actionButton(g, mx, my, "picker_prev", x + w - bw * 2 - 16, y + h - 30, bw, 20,
                tr("上一页"), STYLE_GHOST, pickerPage > 0);
        actionButton(g, mx, my, "picker_next", x + w - bw - 10, y + h - 30, bw, 20,
                tr("下一页"), STYLE_GHOST, pickerPage + 1 < pages);
    }

    private void drawShapePicker(GuiGraphics g, float mx, float my) {
        int w = 572, h = 236;
        int x = (VW - w) / 2, y = (VH - h) / 2;
        box(g, x, y, w, h, 10, 0xFF14101F, 0xFF5D4B95);
        g.drawString(font, tr("选择天赋图形"), x + 16, y + 11, C_GOLD, true);
        g.drawString(font, trimToWidth(tr("选择节点外框；内部图标仍可用「图标」单独选择物品。"), w - 64),
                x + 16, y + 27, C_DIM, false);
        actionButton(g, mx, my, "shapeclose", x + w - 30, y + 8, 20, 18, "×", STYLE_GHOST, true);

        TalentNode node = curNode();
        String current = normalizeShape(node == null ? "circle" : node.shape);
        int gap = 8;
        int tileW = (w - 28 - gap * 4) / 5;
        int tileH = 132;
        int ty = y + 54;
        for (int i = 0; i < TalentNode.SHAPES.size(); i++) {
            String shape = TalentNode.SHAPES.get(i);
            int tx = x + 14 + i * (tileW + gap);
            boolean selected = shape.equals(current);
            boolean hover = in(mx, my, tx, ty, tileW, tileH);
            box(g, tx, ty, tileW, tileH, 8, hover ? 0xFF241D3B : 0xCC14101F,
                    selected ? C_ACCENT : hover ? 0xFF6C56B8 : 0xFF362D50);
            float cx = tx + tileW / 2f;
            float cy = ty + 47f;
            if (selected || hover) {
                fillShape(g, shape, cx, cy, 28f, withAlpha(selected ? C_ACCENT : 0xFFFFFFFF, selected ? 0x30 : 0x16));
            }
            fillShape(g, shape, cx, cy, 23f, selected ? C_ACCENT : 0xFF6C56B8);
            fillShape(g, shape, cx, cy, 20f, 0xFF151126);
            drawGem(g, Math.round(cx), Math.round(cy), 5, selected ? C_GOLD : C_CYAN);

            String label = shapeLabel(shape);
            g.drawString(font, label, tx + (tileW - font.width(label)) / 2, ty + 91,
                    selected ? C_GOLD : C_TEXT, false);
            g.drawString(font, shape, tx + (tileW - font.width(shape)) / 2, ty + 105, C_DIM, false);
            hits.put("shapepick:" + shape, new Hit(tx, ty, tileW, tileH));
        }
        g.drawCenteredString(font, tr("选中的图形会立即应用到当前天赋；也可以随时回来更换。"),
                x + w / 2, y + h - 18, C_DIM);
    }

    private void drawEffectChooser(GuiGraphics g, float mx, float my) {
        int w = 460, h = 182;
        int x = (VW - w) / 2, y = (VH - h) / 2;
        box(g, x, y, w, h, 10, 0xFF14101F, 0xFF5D4B95);
        g.drawCenteredString(font, tr("添加效果"), x + w / 2, y + 11, C_GOLD);
        g.drawCenteredString(font, tr("选择要添加的效果类型："), x + w / 2, y + 26, C_DIM);
        actionButton(g, mx, my, "chooserclose", x + w - 28, y + 6, 20, 18, "×", STYLE_GHOST, true);
        int bw = (w - 28 - 12) / 3;
        int by = y + 48;
        actionButton(g, mx, my, "fxadd:attr", x + 14, by, bw, 72, tr("属性"), STYLE_PRIMARY, true);
        actionButton(g, mx, my, "fxadd:tag", x + 14 + (bw + 6), by, bw, 72, tr("标签"), STYLE_GHOST, true);
        actionButton(g, mx, my, "fxadd:cmd", x + 14 + (bw + 6) * 2, by, bw, 72, tr("指令"), STYLE_GHOST, true);
        g.drawCenteredString(font, tr("属性效果可多条叠加；添加后可以删除。"), x + w / 2, y + h - 28, C_DIM);
    }

    // ---- point-rule / trigger-prerequisite editor --------------------------------------------

    private List<TalentTrigger> triggerEditorList() {
        if ("points".equals(triggerEditorMode)) {
            TalentTree tree = curTree();
            return tree == null ? null : tree.pointRules;
        }
        if ("node".equals(triggerEditorMode)) {
            TalentNode node = curNode();
            return node == null ? null : node.triggerRequires;
        }
        return null;
    }

    private void clearTriggerEditorState() {
        triggerEditorMode = null;
        triggerTypeChooserOpen = false;
        triggerScroll = 0;
        triggerMaxScroll = 0;
    }

    private void openTriggerEditor(String mode) {
        if (!editMode) return;
        if ("points".equals(mode)) {
            if (curTree() == null) return;
        } else if ("node".equals(mode)) {
            if (curNode() == null) return;
        } else {
            return;
        }
        finishEdit();
        pickerMode = null;
        shapePickerOpen = false;
        effectChooserOpen = false;
        jsonEditorOpen = false;
        jsonEditorTarget = "effects";
        contextMenuNodeId = null;
        acquiredOpen = false;
        pagesOpen = false;
        triggerEditorMode = mode;
        triggerTypeChooserOpen = false;
        triggerScroll = 0;
        triggerMaxScroll = 0;
    }

    private void closeTriggerEditor() {
        finishEdit();
        clearTriggerEditorState();
    }

    private String nextRuleId() {
        List<TalentTrigger> rules = triggerEditorList();
        int n = 1;
        if (rules != null) {
            boolean taken = true;
            while (taken) {
                taken = false;
                String candidate = "rule_" + n;
                for (TalentTrigger rule : rules) {
                    if (candidate.equals(rule.id)) {
                        taken = true;
                        break;
                    }
                }
                if (taken) n++;
            }
        }
        return "rule_" + n;
    }

    private void addTriggerFromChooser(String type) {
        if (!TalentTrigger.isValidType(type)) return;
        List<TalentTrigger> triggers = triggerEditorList();
        if (triggers == null) {
            triggerTypeChooserOpen = false;
            return;
        }
        String id = "points".equals(triggerEditorMode) ? nextRuleId() : "";
        triggers.add(new TalentTrigger(id, type, TalentTrigger.ANY, 1, 1));
        dirty = true;
        triggerTypeChooserOpen = false;
        triggerScroll = Integer.MAX_VALUE;
        setNotice(tr("已添加触发器，请在卡片里填写目标、次数与点数。"), C_ACCENT, 3200);
    }

    private String triggerTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case TalentTrigger.ADVANCEMENT -> tr("成就");
            case TalentTrigger.BLOCK_PLACE -> tr("放置方块");
            case TalentTrigger.BLOCK_BREAK -> tr("破坏方块");
            case TalentTrigger.ITEM_USE -> tr("使用物品");
            case TalentTrigger.ENTITY_KILL -> tr("击杀实体");
            case TalentTrigger.XP_GAIN -> tr("获得经验");
            case TalentTrigger.ITEM_PICKUP -> tr("拾取物品");
            case TalentTrigger.ITEM_CRAFTED -> tr("合成物品");
            case TalentTrigger.ITEM_SMELTED -> tr("烧炼物品");
            case TalentTrigger.BLOCK_INTERACT -> tr("交互方块");
            case TalentTrigger.ENTITY_INTERACT -> tr("交互实体");
            case TalentTrigger.DIMENSION_ENTER -> tr("切换维度");
            case TalentTrigger.ITEM_EQUIP -> tr("装备物品");
            case TalentTrigger.PLAYER_DEATH -> tr("玩家死亡");
            case TalentTrigger.ENTITY_HIT -> tr("命中实体");
            case TalentTrigger.DAMAGE_TAKEN -> tr("受到伤害");
            case TalentTrigger.PLAYER_LEVEL -> tr("达到等级");
            case TalentTrigger.BIOME_VISIT -> tr("进入群系");
            default -> type == null ? "?" : type;
        };
    }

    private int triggerTypeColor(String type) {
        return switch (type == null ? "" : type) {
            case TalentTrigger.ADVANCEMENT -> C_GOLD;
            case TalentTrigger.BLOCK_PLACE -> C_CYAN;
            case TalentTrigger.BLOCK_BREAK -> 0xFFFFA58F;
            case TalentTrigger.ITEM_USE -> C_ACCENT;
            case TalentTrigger.ENTITY_KILL -> C_RED;
            case TalentTrigger.XP_GAIN -> C_GREEN;
            case TalentTrigger.ITEM_PICKUP -> C_CYAN;
            case TalentTrigger.ITEM_CRAFTED -> C_GOLD;
            case TalentTrigger.ITEM_SMELTED -> 0xFFFFA58F;
            case TalentTrigger.BLOCK_INTERACT -> C_ACCENT;
            case TalentTrigger.ENTITY_INTERACT -> C_RED;
            case TalentTrigger.DIMENSION_ENTER -> C_CYAN;
            case TalentTrigger.ITEM_EQUIP -> C_GREEN;
            case TalentTrigger.PLAYER_DEATH -> C_RED;
            case TalentTrigger.ENTITY_HIT -> C_RED;
            case TalentTrigger.DAMAGE_TAKEN -> 0xFFFFA58F;
            case TalentTrigger.PLAYER_LEVEL -> C_GREEN;
            case TalentTrigger.BIOME_VISIT -> C_CYAN;
            default -> C_DIM;
        };
    }

    private String triggerTargetLabel(TalentTrigger trigger) {
        if (trigger == null) return "";
        if (!trigger.targetIsAny()) return trigger.normalizedTarget();
        return switch (trigger.type == null ? "" : trigger.type) {
            case TalentTrigger.ADVANCEMENT -> tr("任意成就");
            case TalentTrigger.BLOCK_PLACE, TalentTrigger.BLOCK_BREAK,
                    TalentTrigger.BLOCK_INTERACT -> tr("任意方块");
            case TalentTrigger.ITEM_USE, TalentTrigger.ITEM_PICKUP, TalentTrigger.ITEM_CRAFTED,
                    TalentTrigger.ITEM_SMELTED, TalentTrigger.ITEM_EQUIP -> tr("任意物品");
            case TalentTrigger.ENTITY_KILL, TalentTrigger.ENTITY_INTERACT,
                    TalentTrigger.ENTITY_HIT -> tr("任意实体");
            case TalentTrigger.DIMENSION_ENTER -> tr("任意维度");
            case TalentTrigger.DAMAGE_TAKEN -> tr("任意伤害");
            case TalentTrigger.BIOME_VISIT -> tr("任意群系");
            default -> tr("任意");
        };
    }

    private String triggerTargetPlaceholder(String type) {
        return switch (type == null ? "" : type) {
            case TalentTrigger.ADVANCEMENT -> tr("留空 = 任意成就，例如 minecraft:story/root");
            case TalentTrigger.BLOCK_PLACE, TalentTrigger.BLOCK_BREAK ->
                    tr("留空 = 任意方块，例如 minecraft:stone，或标签 #minecraft:logs");
            case TalentTrigger.ITEM_USE -> tr("留空 = 任意物品，例如 minecraft:apple，或标签 #minecraft:logs");
            case TalentTrigger.ENTITY_KILL -> tr("留空 = 任意实体，例如 minecraft:zombie，或标签 #minecraft:skeletons");
            case TalentTrigger.ITEM_PICKUP -> tr("留空 = 任意物品，例如 minecraft:diamond，或标签 #minecraft:logs");
            case TalentTrigger.ITEM_CRAFTED -> tr("留空 = 任意物品，例如 minecraft:crafting_table，或标签 #minecraft:logs");
            case TalentTrigger.ITEM_SMELTED -> tr("留空 = 任意物品，例如 minecraft:iron_ingot，或标签 #minecraft:logs");
            case TalentTrigger.BLOCK_INTERACT -> tr("留空 = 任意方块，例如 minecraft:chest，或标签 #minecraft:logs");
            case TalentTrigger.ENTITY_INTERACT -> tr("留空 = 任意实体，例如 minecraft:villager，或标签 #minecraft:skeletons");
            case TalentTrigger.DIMENSION_ENTER -> tr("留空 = 任意维度，例如 minecraft:the_nether");
            case TalentTrigger.ITEM_EQUIP -> tr("留空 = 任意物品，例如 minecraft:diamond_helmet，或标签 #minecraft:logs");
            case TalentTrigger.ENTITY_HIT -> tr("留空 = 任意实体，例如 minecraft:zombie，或标签 #minecraft:skeletons");
            case TalentTrigger.DAMAGE_TAKEN -> tr("留空 = 任意伤害类型，例如 minecraft:lava 或 minecraft:fall");
            case TalentTrigger.BIOME_VISIT -> tr("留空 = 任意群系，例如 minecraft:plains，或标签 #minecraft:is_forest");
            default -> "";
        };
    }

    private String triggerSummary(TalentTrigger trigger) {
        if (trigger == null) return "?";
        if (trigger.isXp()) return tr("获得经验 × %s", Math.max(1, trigger.count));
        if (trigger.isPlayerDeath()) return tr("死亡 × %s", Math.max(1, trigger.count));
        if (trigger.isPlayerLevel()) return tr("达到 %s 级", Math.max(1, trigger.count));
        if (TalentTrigger.BIOME_VISIT.equals(trigger.type)) {
            return tr("进入群系：%s × %s", triggerTargetLabel(trigger), Math.max(1, trigger.count));
        }
        String text = triggerTypeLabel(trigger.type) + "：" + triggerTargetLabel(trigger);
        if (!trigger.isAdvancement()) text += " × " + Math.max(1, trigger.count);
        return text;
    }

    private void drawTriggerEditor(GuiGraphics g, float mx, float my) {
        boolean pointRules = "points".equals(triggerEditorMode);
        TalentNode node = pointRules ? null : curNode();
        boolean anyTriggers = node != null && node.triggerModeIsAny();
        int x = TRIG_X, y = TRIG_Y, w = TRIG_W, h = TRIG_H;
        box(g, x, y, w, h, 10, 0xFF14101F, 0xFF6C56B8);
        hits.put("trig:bg", new Hit(x, y, w, h));
        g.drawString(font, pointRules ? tr("天赋点获取设置") : tr("触发前置设置"),
                x + 16, y + 10, C_GOLD, true);
        String subject = "";
        if (pointRules) {
            TalentTree tree = curTree();
            if (tree != null) subject = loc(tree.name == null || tree.name.isBlank() ? tree.id : tree.name);
        } else if (node != null) {
            subject = loc(node.name == null || node.name.isBlank() ? node.id : node.name);
        }
        String subtitle = pointRules
                ? tr("为天赋页「%s」配置专属点数来源；每条规则每累计指定次数/经验，就给本页奖励点数。", subject)
                : anyTriggers
                ? tr("为天赋「%s」添加额外的触发前置；触发前置满足任意一个即可，普通前置仍须满足自身的组合要求。", subject)
                : tr("为天赋「%s」添加额外的触发前置；普通前置按自身组合满足，且所有触发前置满足后才能学习。", subject);
        g.drawString(font, trimToWidth(subtitle, pointRules ? w - 204 : w - 374), x + 16, y + 25, C_DIM, false);
        if (!pointRules && node != null) {
            actionButton(g, mx, my, "trig:mode", x + w - 354, y + 7, 164, 22,
                    anyTriggers ? tr("触发前置：任意一个") : tr("触发前置：全部满足"), STYLE_GHOST, true);
        }
        actionButton(g, mx, my, "trig:json", x + w - 184, y + 7, 84, 22,
                pointRules ? tr("规则 JSON") : tr("触发 JSON"), STYLE_GHOST, true);
        actionButton(g, mx, my, "trig:close", x + w - 30, y + 6, 20, 20, "×", STYLE_GHOST, true);
        g.fill(x + 12, y + 42, x + w - 12, y + 43, 0x552E2745);

        int top = y + 50;
        int bottom = y + h - 46;
        int available = Math.max(1, bottom - top);
        List<TalentTrigger> triggers = triggerEditorList();
        if (triggers == null) {
            triggerMaxScroll = 0;
            triggerScroll = 0;
            g.drawCenteredString(font, tr("当前内容已不存在。"), x + w / 2, top + 50, C_MUTED);
        } else {
            int contentH = 0;
            for (int i = 0; i < triggers.size(); i++) contentH += TRIG_CARD_H + 6;
            if (contentH > 0) contentH -= 6;
            triggerMaxScroll = Math.max(0, contentH - available);
            triggerScroll = clampInt(triggerScroll, 0, triggerMaxScroll);
            int cardX = x + 14;
            int cardW = w - 38;
            if (triggers.isEmpty()) {
                g.drawCenteredString(font, pointRules ? tr("还没有点数获取规则。") : tr("还没有触发前置。"),
                        x + w / 2, top + 58, C_MUTED);
                g.drawCenteredString(font, pointRules
                                ? tr("点下方「+ 添加规则」创建，或使用右上角的 JSON 编辑。")
                                : tr("点下方「+ 添加触发前置」创建，或使用右上角的 JSON 编辑。"),
                        x + w / 2, top + 76, C_DIM);
            } else {
                int sx1 = Math.round(uiOffX + (x + 6) * uiScale);
                int sy1 = Math.round(uiOffY + (top - 2) * uiScale);
                int sx2 = Math.round(uiOffX + (x + w - 8) * uiScale);
                int sy2 = Math.round(uiOffY + bottom * uiScale);
                g.enableScissor(sx1, sy1, sx2, sy2);
                hitClip = new int[]{top, bottom};
                int cy = top - triggerScroll;
                for (int i = 0; i < triggers.size(); i++) {
                    if (cy + TRIG_CARD_H >= top - 2 && cy <= bottom + 2) {
                        drawTriggerCard(g, mx, my, triggers, i, cardX, cy, cardW, pointRules);
                    }
                    cy += TRIG_CARD_H + 6;
                }
                hitClip = null;
                g.disableScissor();
                if (triggerMaxScroll > 0) {
                    int trackX = x + w - 14;
                    int trackH = bottom - top;
                    int thumbH = Math.max(16, trackH * available / Math.max(1, contentH));
                    int thumbY = top + (trackH - thumbH) * triggerScroll / triggerMaxScroll;
                    g.fill(trackX, top, trackX + 2, bottom, 0x55241E38);
                    g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, C_ACCENT_DEEP);
                }
            }
        }

        actionButton(g, mx, my, "trig:add", x + 14, y + h - 32, 140, 24,
                pointRules ? tr("+ 添加规则") : tr("+ 添加触发前置"), STYLE_PRIMARY, true);
        String hint = tr("修改会立即写入编辑稿，关闭后请点「保存」。");
        g.drawString(font, trimToWidth(hint, w - 292), x + 168, y + h - 25, C_DIM, false);
        actionButton(g, mx, my, "trig:done", x + w - 98, y + h - 32, 82, 24, tr("完成"), STYLE_GOLD, true);
    }

    private void drawTriggerCard(GuiGraphics g, float mx, float my, List<TalentTrigger> triggers, int index,
                                 int x, int y, int w, boolean pointRules) {
        TalentTrigger trigger = triggers.get(index);
        int h = TRIG_CARD_H;
        box(g, x, y, w, h, 6, 0xC7100D1C, 0xFF3D3358);
        String label = triggerTypeLabel(trigger.type);
        int color = triggerTypeColor(trigger.type);
        int lw = font.width(label);
        box(g, x + 8, y + 5, lw + 12, 14, 4, 0xFF171223, color);
        g.drawString(font, label, x + 14, y + 8, color, false);
        if (pointRules) {
            String idText = tr("规则 ID：%s", trigger.id == null || trigger.id.isBlank() ? "?" : trigger.id);
            int idX = x + 8 + lw + 24;
            int idW = x + w - 32 - idX;
            if (idW > 24) g.drawString(font, trimToWidth(idText, idW), idX, y + 8, C_DIM, false);
        }
        actionButton(g, mx, my, "trig:delete:" + index, x + w - 24, y + 4, 18, 14, "×", STYLE_GHOST, true);

        int innerX = x + 8;
        int innerW = w - 16;
        int gap = 8;
        int pointsW = pointRules ? 96 : 0;
        int countW = trigger.isAdvancement() ? 0 : 104;
        int usedRight = (countW > 0 ? countW + gap : 0) + (pointsW > 0 ? pointsW + gap : 0);
        int fx = innerX;
        if (trigger.usesTarget()) {
            int tw = Math.max(80, innerW - usedRight);
            drawLabel(g, tr("目标"), fx, y + 22);
            drawField(g, mx, my, "trig." + index + ".target", fx, y + 32, tw, 18);
            fx += tw + gap;
        }
        if (countW > 0) {
            drawLabel(g, triggerCountLabel(trigger), fx, y + 22);
            drawField(g, mx, my, "trig." + index + ".count", fx, y + 32, countW, 18);
            fx += countW + gap;
        }
        if (pointsW > 0) {
            int px = x + w - 8 - pointsW;
            drawLabel(g, tr("奖励点数"), px, y + 22);
            drawField(g, mx, my, "trig." + index + ".points", px, y + 32, pointsW, 18);
        }
    }

    private String triggerCountLabel(TalentTrigger trigger) {
        if (trigger.isXp()) return tr("所需经验");
        if (trigger.isPlayerLevel()) return tr("目标等级");
        return tr("所需次数");
    }

    private void drawTriggerTypeChooser(GuiGraphics g, float mx, float my) {
        int w = 600;
        int cols = 4;
        int bh = 42;
        int rows = Math.max(1, (TalentTrigger.TYPES.size() + cols - 1) / cols);
        // Grow with the number of types so every type stays visible inside the 960x540 canvas.
        int h = 52 + rows * (bh + 8) - 8 + 14;
        int x = (VW - w) / 2, y = (VH - h) / 2;
        g.fill(0, 0, VW, VH, 0x80000000);
        box(g, x, y, w, h, 10, 0xFF14101F, 0xFF6C56B8);
        hits.put("trigtype:bg", new Hit(x, y, w, h));
        g.drawCenteredString(font, tr("选择触发器类型"), x + w / 2, y + 12, C_GOLD);
        g.drawCenteredString(font, tr("添加后可在卡片里填写目标、次数与点数。"), x + w / 2, y + 28, C_DIM);
        actionButton(g, mx, my, "trigtypeclose", x + w - 30, y + 8, 20, 18, "×", STYLE_GHOST, true);
        int bw = (w - 28 - (cols - 1) * 8) / cols;
        for (int i = 0; i < TalentTrigger.TYPES.size(); i++) {
            String type = TalentTrigger.TYPES.get(i);
            int bx = x + 14 + (i % cols) * (bw + 8);
            int by = y + 52 + (i / cols) * (bh + 8);
            actionButton(g, mx, my, "trigtype:" + type, bx, by, bw, bh, triggerTypeLabel(type),
                    STYLE_GHOST, true);
        }
    }

    private void drawJsonEditor(GuiGraphics g, float mx, float my) {
        int x = 130, y = 24, w = 700, h = 492;
        box(g, x, y, w, h, 10, 0xFF14101F, 0xFF5D4B95);
        String title = tr("效果 JSON（高级）");
        String subtitle = tr("给熟悉 JSON 的作者：直接编辑此节点的效果数组。Enter 换行，Ctrl+Enter 应用。");
        if ("triggers".equals(jsonEditorTarget)) {
            if ("points".equals(triggerEditorMode)) {
                title = tr("点数获取规则 JSON（高级）");
                subtitle = tr("直接编辑当前天赋页的 point_rules 数组。Enter 换行，Ctrl+Enter 应用。");
            } else {
                title = tr("触发前置 JSON（高级）");
                subtitle = tr("直接编辑当前天赋的 trigger_requires 数组。Enter 换行，Ctrl+Enter 应用。");
            }
        }
        g.drawString(font, title, x + 16, y + 10, C_GOLD, true);
        g.drawString(font, trimToWidth(subtitle, w - 32),
                x + 16, y + 25, C_DIM, false);
        int tx = x + 14, ty = y + 42, tw = w - 28, th = h - 110;
        jsonTextX = tx;
        jsonTextY = ty;
        jsonTextW = tw;
        jsonTextH = th;
        box(g, tx, ty, tw, th, 5, 0xFF0B0815, 0xFF453A68);
        String[] lines = editText.split("\n", -1);
        int lineHeight = 10;
        int visible = Math.max(1, (th - 12) / lineHeight);
        int cursorLine = jsonLineOfCursor();
        if (lastJsonCursor != cursor) {
            if (cursorLine < jsonScroll) jsonScroll = cursorLine;
            else if (cursorLine >= jsonScroll + visible) jsonScroll = cursorLine - visible + 1;
            lastJsonCursor = cursor;
        }
        jsonScroll = clampInt(jsonScroll, 0, Math.max(0, lines.length - visible));
        int sx1 = Math.round(uiOffX + (tx + 1) * uiScale);
        int sy1 = Math.round(uiOffY + (ty + 1) * uiScale);
        int sx2 = Math.round(uiOffX + (tx + tw - 1) * uiScale);
        int sy2 = Math.round(uiOffY + (ty + th - 1) * uiScale);
        g.enableScissor(sx1, sy1, sx2, sy2);
        for (int i = 0; i < visible; i++) {
            int li = jsonScroll + i;
            if (li >= lines.length) break;
            g.drawString(font, lines[li], tx + 6, ty + 6 + i * lineHeight, C_TEXT, false);
        }
        if (focused != null && JSON_EDITOR_FIELD.equals(focused)
                && cursorLine >= jsonScroll && cursorLine < jsonScroll + visible && (Util.getMillis() / 500) % 2 == 0) {
            int start = cursor;
            while (start > 0 && editText.charAt(start - 1) != '\n') start--;
            int cx = tx + 6 + font.width(editText.substring(start, Math.min(cursor, editText.length())));
            int cy = ty + 4 + (cursorLine - jsonScroll) * lineHeight;
            g.fill(cx, cy, cx + 1, cy + 9, C_TEXT);
        }
        g.disableScissor();
        if (lines.length > visible) {
            int barTrackTop = ty + 6;
            int barTrackH = th - 14;
            int thumbH = Math.max(14, barTrackH * visible / lines.length);
            int thumbY = barTrackTop + (barTrackH - thumbH) * jsonScroll / Math.max(1, lines.length - visible);
            g.fill(tx + tw - 5, barTrackTop, tx + tw - 3, barTrackTop + barTrackH, 0x44241E38);
            g.fill(tx + tw - 5, thumbY, tx + tw - 3, thumbY + thumbH, C_ACCENT_DEEP);
        }
        if (jsonError != null && !jsonError.isEmpty()) {
            g.drawString(font, trimToWidth(jsonError, tw), tx, y + h - 58, C_RED, false);
        }
        actionButton(g, mx, my, "json:cancel", x + w - 142, y + h - 34, 62, 22, tr("取消"), STYLE_GHOST, true);
        actionButton(g, mx, my, "json:apply", x + w - 74, y + h - 34, 60, 22, tr("应用"), STYLE_PRIMARY, true);
        hits.put("field:" + JSON_EDITOR_FIELD, new Hit(tx, ty, tw, th));
    }

    private int jsonLineOfCursor() {
        int line = 0;
        int max = Math.min(cursor, editText.length());
        for (int i = 0; i < max; i++) if (editText.charAt(i) == '\n') line++;
        return line;
    }

    private void moveJsonCursor(int dir, boolean extend) {
        int start = cursor;
        while (start > 0 && editText.charAt(start - 1) != '\n') start--;
        int end = cursor;
        while (end < editText.length() && editText.charAt(end) != '\n') end++;
        int col = cursor - start;
        int target;
        if (dir < 0) {
            if (start <= 0) target = 0;
            else {
                int prevEnd = start - 1;
                int prevStart = prevEnd;
                while (prevStart > 0 && editText.charAt(prevStart - 1) != '\n') prevStart--;
                target = prevStart + Math.min(col, prevEnd - prevStart);
            }
        } else {
            if (end >= editText.length()) target = editText.length();
            else {
                int nextStart = end + 1;
                int nextEnd = editText.indexOf('\n', nextStart);
                if (nextEnd < 0) nextEnd = editText.length();
                target = nextStart + Math.min(col, nextEnd - nextStart);
            }
        }
        moveCursor(target, extend);
    }

    private void jsonLineEdge(boolean home, boolean extend) {
        int start = cursor;
        while (start > 0 && editText.charAt(start - 1) != '\n') start--;
        int end = cursor;
        while (end < editText.length() && editText.charAt(end) != '\n') end++;
        moveCursor(home ? start : end, extend);
    }

    private void placeJsonCursor(float mx, float my) {
        if (jsonTextW <= 0) return;
        int visible = Math.max(1, (jsonTextH - 12) / 10);
        String[] lines = editText.split("\n", -1);
        int line = jsonScroll + clampInt((int) ((my - jsonTextY - 6) / 10), 0, visible - 1);
        line = clampInt(line, 0, lines.length - 1);
        int start = 0;
        for (int i = 0; i < line; i++) start += lines[i].length() + 1;
        int col = 0;
        while (col < lines[line].length()
                && font.width(lines[line].substring(0, col + 1)) <= mx - jsonTextX - 6) col++;
        cursor = start + col;
        selAnchor = cursor;
        focused = JSON_EDITOR_FIELD;
    }

    private void openJsonEditor() {
        TalentNode node = curNode();
        if (node == null || !editMode) return;
        pickerMode = null;
        effectChooserOpen = false;
        jsonEditorTarget = "effects";
        jsonEditorOpen = true;
        jsonError = null;
        jsonScroll = 0;
        lastJsonCursor = -1;
        focused = JSON_EDITOR_FIELD;
        editText = TalentJson.effectsToJsonPretty(node.effects);
        editOriginal = editText;
        cursor = editText.length();
        selAnchor = cursor;
    }

    private void closeJsonEditor(boolean applied) {
        jsonEditorOpen = false;
        jsonEditorTarget = "effects";
        jsonError = null;
        jsonScroll = 0;
        lastJsonCursor = -1;
        if (focused != null && JSON_EDITOR_FIELD.equals(focused)) clearEditFocus();
    }

    private void applyJsonEditor() {
        if (!jsonEditorOpen) return;
        if ("triggers".equals(jsonEditorTarget)) {
            applyTriggersJsonEditor();
            return;
        }
        try {
            List<TalentEffect> parsed = TalentJson.parseEffects(editText == null ? "" : editText.trim());
            TalentNode node = curNode();
            if (node == null) {
                closeJsonEditor(false);
                return;
            }
            node.effects = parsed;
            dirty = true;
            closeJsonEditor(true);
            setNotice(tr("效果已更新。"), C_GREEN, 3000);
        } catch (TalentFormatException e) {
            jsonError = e.phrase.resolve();
            setNotice(jsonError, C_RED, 5000);
        }
    }

    private void openTriggersJsonEditor() {
        if (!editMode || triggerEditorMode == null) return;
        List<TalentTrigger> triggers = triggerEditorList();
        if (triggers == null) return;
        triggerTypeChooserOpen = false;
        finishEdit();
        jsonEditorTarget = "triggers";
        jsonEditorOpen = true;
        jsonError = null;
        jsonScroll = 0;
        lastJsonCursor = -1;
        focused = JSON_EDITOR_FIELD;
        editText = TalentJson.triggersToJsonPretty(triggers, "points".equals(triggerEditorMode));
        editOriginal = editText;
        cursor = editText.length();
        selAnchor = cursor;
    }

    private void applyTriggersJsonEditor() {
        if (!jsonEditorOpen || !"triggers".equals(jsonEditorTarget)) return;
        boolean pointRules = "points".equals(triggerEditorMode);
        List<TalentTrigger> parsed;
        try {
            parsed = TalentJson.parseTriggers(editText == null ? "" : editText.trim(), pointRules);
        } catch (TalentFormatException e) {
            jsonError = e.phrase.resolve();
            setNotice(jsonError, C_RED, 5000);
            return;
        }
        if (!editMode) {
            closeJsonEditor(false);
            return;
        }
        if (pointRules) {
            TalentTree tree = curTree();
            if (tree == null) {
                closeJsonEditor(false);
                return;
            }
            TalentJson.ensureTriggerIds(parsed);
            tree.pointRules = parsed;
        } else {
            TalentNode node = curNode();
            if (node == null) {
                closeJsonEditor(false);
                return;
            }
            node.triggerRequires = parsed;
        }
        dirty = true;
        closeJsonEditor(true);
        setNotice(tr("触发器已更新。"), C_GREEN, 3000);
    }

    // ---- searchable pickers ------------------------------------------------------------------

    private static final int PICKER_PAGE_SIZE = 20;

    private String effectivePickerQuery() {
        if (PICKER_SEARCH_FIELD.equals(focused)) return editText == null ? "" : editText;
        return pickerQuery == null ? "" : pickerQuery;
    }

    private void ensurePickerFilter() {
        String q = effectivePickerQuery().trim().toLowerCase(Locale.ROOT);
        if (q.equals(pickerFilterCache)) return;
        pickerFilterCache = q;
        pickerPage = 0;
        pickerFiltered = new ArrayList<>();
        if ("icon".equals(pickerMode) && q.isEmpty()) {
            pickerFiltered.addAll(pickerInventory);
            return;
        }
        for (PickEntry e : pickerAll) {
            if (q.isEmpty() || e.name.toLowerCase(Locale.ROOT).contains(q)
                    || e.id.toLowerCase(Locale.ROOT).contains(q)) {
                pickerFiltered.add(e);
            }
        }
    }

    private int pickerPageCount() {
        return Math.max(1, (pickerFiltered.size() + PICKER_PAGE_SIZE - 1) / PICKER_PAGE_SIZE);
    }

    private String pickerCurrentId() {
        if ("icon".equals(pickerMode)) {
            if ("tree.icon".equals(pickerIconTarget)) {
                TalentTree tree = curTree();
                return tree == null ? "" : nvl(tree.icon);
            }
            TalentNode node = curNode();
            return node == null ? "" : nvl(node.icon);
        }
        TalentNode node = curNode();
        if (node == null || pickerEffectIndex < 0 || pickerEffectIndex >= node.effects.size()) return "";
        TalentEffect effect = node.effects.get(pickerEffectIndex);
        return effect.str("attribute", "");
    }

    private void openPickerCommon(String mode) {
        if (!editMode) return;
        clearEditFocus();
        shapePickerOpen = false;
        pickerMode = mode;
        pickerQuery = "";
        pickerFilterCache = null;
        pickerFiltered = new ArrayList<>();
        pickerPage = 0;
        focused = PICKER_SEARCH_FIELD;
        editText = "";
        editOriginal = "";
        cursor = 0;
        selAnchor = 0;
    }

    private void openShapePicker() {
        if (!editMode || curNode() == null) return;
        clearEditFocus();
        if (pickerMode != null) closePicker();
        effectChooserOpen = false;
        jsonEditorOpen = false;
        contextMenuNodeId = null;
        shapePickerOpen = true;
    }

    private void openIconPicker(String target) {
        openPickerCommon("icon");
        pickerIconTarget = target;
        pickerEffectIndex = -1;
        pickerAll = buildItemEntries();
        pickerInventory = buildInventoryEntries();
    }

    private void openAttributePicker(int effectIndex) {
        openPickerCommon("attribute");
        pickerIconTarget = null;
        pickerEffectIndex = effectIndex;
        pickerAll = buildAttributeEntries();
        pickerInventory = new ArrayList<>();
    }

    private void focusPickerSearch() {
        if (pickerMode == null) return;
        focused = PICKER_SEARCH_FIELD;
        editText = pickerQuery == null ? "" : pickerQuery;
        editOriginal = editText;
        cursor = editText.length();
        selAnchor = cursor;
    }

    private void closePicker() {
        pickerMode = null;
        pickerIconTarget = null;
        pickerEffectIndex = -1;
        pickerAll = new ArrayList<>();
        pickerFiltered = new ArrayList<>();
        pickerInventory = new ArrayList<>();
        pickerQuery = "";
        pickerFilterCache = null;
        pickerPage = 0;
        if (focused != null && PICKER_SEARCH_FIELD.equals(focused)) clearEditFocus();
    }

    private void choosePickerResult(int index) {
        if (pickerMode == null || index < 0 || index >= pickerFiltered.size()) return;
        PickEntry e = pickerFiltered.get(index);
        String mode = pickerMode;
        TalentNode node = curNode();
        boolean ok = false;
        if ("icon".equals(mode)) {
            if ("tree.icon".equals(pickerIconTarget)) {
                TalentTree tree = curTree();
                if (tree != null) { tree.icon = e.id; ok = true; }
            } else if (node != null) {
                node.icon = e.id;
                ok = true;
            }
        } else if (node != null && pickerEffectIndex >= 0 && pickerEffectIndex < node.effects.size()) {
            TalentEffect effect = node.effects.get(pickerEffectIndex);
            effect.raw.addProperty("attribute", e.id);
            ok = true;
        }
        if (ok) {
            dirty = true;
            setNotice(tr("已选择：%s", e.name), C_GREEN, 2600);
        }
        closePicker();
    }

    private List<PickEntry> buildItemEntries() {
        List<PickEntry> out = new ArrayList<>();
        try {
            for (Item item : ForgeRegistries.ITEMS.getValues()) {
                if (item == Items.AIR) continue;
                ResourceLocation rl = ForgeRegistries.ITEMS.getKey(item);
                if (rl == null) continue;
                ItemStack stack = new ItemStack(item);
                out.add(new PickEntry(rl.toString(), stack.getHoverName().getString(), false));
            }
        } catch (Throwable ignored) {
        }
        out.sort((a, b) -> {
            int c = a.name.compareToIgnoreCase(b.name);
            return c != 0 ? c : a.id.compareTo(b.id);
        });
        return out;
    }

    private List<PickEntry> buildInventoryEntries() {
        LinkedHashMap<String, PickEntry> map = new LinkedHashMap<>();
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                for (ItemStack stack : mc.player.getInventory().items) {
                    if (stack == null || stack.isEmpty()) continue;
                    ResourceLocation rl = ForgeRegistries.ITEMS.getKey(stack.getItem());
                    if (rl == null) continue;
                    String id = rl.toString();
                    if (!map.containsKey(id)) map.put(id, new PickEntry(id, stack.getHoverName().getString(), false));
                }
            }
        } catch (Throwable ignored) {
        }
        return new ArrayList<>(map.values());
    }

    private List<PickEntry> buildAttributeEntries() {
        List<PickEntry> out = new ArrayList<>();
        try {
            for (Attribute attr : ForgeRegistries.ATTRIBUTES.getValues()) {
                ResourceLocation rl = ForgeRegistries.ATTRIBUTES.getKey(attr);
                if (rl == null) continue;
                String id = rl.toString();
                String name = attributeName(id);
                out.add(new PickEntry(id, name, false));
            }
        } catch (Throwable ignored) {
        }
        out.sort((a, b) -> {
            int c = a.name.compareToIgnoreCase(b.name);
            return c != 0 ? c : a.id.compareTo(b.id);
        });
        return out;
    }


    // ===========================================================================================
    // Rendering — floating pages strip
    // ===========================================================================================

    private void drawPagesWindow(GuiGraphics g, float mx, float my) {
        int x = PAGES_X, y = PAGES_Y, w = PAGES_W, h = PAGES_H;
        box(g, x, y, w, h, 10, 0xF214101F, C_PANEL_BORDER);
        hits.put("pages_bg", new Hit(x, y, w, h));

        boolean overflow = dataset.trees.size() > pagesCapacity(false);
        int visible = pagesVisibleCount();
        int maxScroll = Math.max(0, dataset.trees.size() - visible);
        sidebarScroll = clampInt(sidebarScroll, 0, maxScroll);
        int rightReserve = pagesRightButtonWidth();
        int cardsX = x + 10 + (overflow ? 26 : 0);
        int cardsRight = x + w - 10 - rightReserve - (overflow ? 26 : 0);
        int cardY = y + 10;
        int cardH = 44;

        if (dataset.trees.isEmpty()) {
            g.drawString(font, tr("暂无天赋页"), cardsX + 4, y + 27, C_DIM, false);
        }
        for (int i = sidebarScroll; i < dataset.trees.size() && i < sidebarScroll + visible; i++) {
            TalentTree tree = dataset.trees.get(i);
            int cx = cardsX + (i - sidebarScroll) * (PAGE_CARD_W + PAGE_GAP);
            if (cx + PAGE_CARD_W > cardsRight + 1) break;
            boolean selected = tree.id.equals(treeId);
            boolean hover = in(mx, my, cx, cardY, PAGE_CARD_W, cardH);
            box(g, cx, cardY, PAGE_CARD_W, cardH, 7, selected ? 0xFF2A2250 : hover ? 0xCC1D182F : 0x6614101F,
                    selected ? C_ACCENT : hover ? 0xFF5A4B83 : 0x00000000);
            if (selected) g.fill(cx + 2, cardY + 8, cx + 4, cardY + cardH - 8, C_GOLD);
            drawItemIcon(g, tree.icon, cx + 18, cardY + 22, 16);
            String label = trimToWidth(loc(tree.name == null || tree.name.isBlank() ? tree.id : tree.name),
                    PAGE_CARD_W - 40);
            g.drawString(font, label, cx + 32, cardY + 8, selected ? C_TEXT : 0xFFD8D0EC, false);
            String prog = trimToWidth(tr("%s / %s 已学", ownedCount(tree), tree.talents.size()), PAGE_CARD_W - 38);
            g.drawString(font, prog, cx + 32, cardY + 23, selected ? C_GOLD : C_DIM, false);
            hits.put("tree:" + tree.id, new Hit(cx, cardY, PAGE_CARD_W, cardH));
        }

        if (overflow) {
            actionButton(g, mx, my, "pages_prev", x + 6, y + 22, 18, 20, "<", STYLE_GHOST, sidebarScroll > 0);
            actionButton(g, mx, my, "pages_next", cardsRight + 4, y + 22, 18, 20, ">", STYLE_GHOST,
                    sidebarScroll < maxScroll);
        }
        if (editMode) {
            int bx = x + w - 10 - PAGE_NEW_W;
            actionButton(g, mx, my, "new_tree", bx, y + 18, PAGE_NEW_W, 28, tr("+ 新建天赋页"), STYLE_GHOST, true);
        }
    }

    private int ownedCount(TalentTree tree) {
        int owned = 0;
        for (TalentNode n : tree.talents) {
            if (TalentClientState.rank(tree.id, n.id) > 0) owned++;
        }
        return owned;
    }

    // ===========================================================================================
    // Rendering — viewport
    // ===========================================================================================

    private void drawViewport(GuiGraphics g, float mx, float my) {
        box(g, viewX(), VIEW_Y, viewW(), VIEW_H, 10, 0xFF000000, C_PANEL_BORDER);
        drawSnapGrid(g);

        TalentTree tree = curTree();
        if (tree == null) {
            drawEmptyState(g, mx, my, false);
            return;
        }
        if (tree.talents.isEmpty()) {
            drawEmptyState(g, mx, my, true);
            return;
        }

        int sx1 = Math.round(uiOffX + viewX() * uiScale);
        int sy1 = Math.round(uiOffY + VIEW_Y * uiScale);
        int sx2 = Math.round(uiOffX + (viewX() + viewW()) * uiScale);
        int sy2 = Math.round(uiOffY + (VIEW_Y + VIEW_H) * uiScale);
        g.enableScissor(sx1, sy1, sx2, sy2);
        drawConnections(g, tree);
        drawNodes(g, tree, mx, my);
        g.disableScissor();

        if (linkMode) drawLinkBanner(g);
        if (!detailOpen) {
            if (editMode) drawEditHint(g);
            else drawBottomHint(g);
        }
    }

    /** Subtle dots at coarse grid intersections so the snap target is visible while arranging. */
    private void drawSnapGrid(GuiGraphics g) {
        float step = GRID * zoom;
        if (step < 14f) return;
        float cx = viewX() + viewW() / 2f + panX;
        float cy = VIEW_Y + VIEW_H / 2f + panY;
        int firstX = (int) Math.ceil((viewX() + 10 - cx) / step);
        int lastX = (int) Math.floor((viewX() + viewW() - 10 - cx) / step);
        int firstY = (int) Math.ceil((VIEW_Y + 10 - cy) / step);
        int lastY = (int) Math.floor((VIEW_Y + VIEW_H - 10 - cy) / step);
        int color = 0x1EB79BFF;
        for (int ix = firstX; ix <= lastX; ix++) {
            for (int iy = firstY; iy <= lastY; iy++) {
                int px = Math.round(cx + ix * step);
                int py = Math.round(cy + iy * step);
                g.fill(px - 1, py - 1, px + 1, py + 1, color);
            }
        }
    }

    private void drawEmptyState(GuiGraphics g, float mx, float my, boolean hasTree) {
        int cx = viewX() + viewW() / 2;
        int visibleTop = pagesOpen ? PAGES_Y + PAGES_H + 8 : VIEW_Y + 6;
        int visibleBottom = detailOpen ? detailTop() - 8 : VIEW_Y + VIEW_H - 20;
        String title = hasTree ? tr("此页尚无天赋") : tr("尚未配置天赋");
        String line1 = hasTree ? tr("这个天赋页是空的。") : tr("整合包作者还没有添加任何天赋内容。");
        String line2;
        if (editMode && hasTree) {
            line2 = tr("在画布空白处右键，即可按网格创建第一个天赋。");
        } else if (TalentClientState.canEdit) {
            line2 = tr("你可以进入作者编辑模式，用可视化的方式创建天赋树。");
        } else {
            line2 = tr("请联系整合包作者，或按 K 随时回来看看。");
        }
        String hint = hasTree ? tr("右键空白处创建天赋") : tr("先在下方编辑浮窗填写页名称，再开始添加天赋");
        if (visibleBottom - visibleTop < 140) {
            int y = visibleTop + 2;
            g.drawCenteredString(font, title, cx, y, C_TEXT);
            y += 16;
            g.drawCenteredString(font, line1, cx, y, C_MUTED);
            y += 14;
            g.drawCenteredString(font, trimToWidth(line2, viewW() - 60), cx, y, C_DIM);
            if (editMode) g.drawCenteredString(font, trimToWidth(hint, viewW() - 60), cx, y + 16, C_DIM);
            if (TalentClientState.canEdit && !editMode) {
                actionButton(g, mx, my, "enter_edit_main", cx - 84, y + 14, 168, 24,
                        tr("进入作者编辑模式"), STYLE_GOLD, true);
            }
            return;
        }
        int cy = (visibleTop + visibleBottom) / 2 - 50;
        drawSigil(g, cx, cy);
        g.drawCenteredString(font, title, cx, cy + 58, C_TEXT);
        g.drawCenteredString(font, line1, cx, cy + 76, C_MUTED);
        g.drawCenteredString(font, trimToWidth(line2, viewW() - 60), cx, cy + 90, C_DIM);
        if (TalentClientState.canEdit && !editMode) {
            actionButton(g, mx, my, "enter_edit_main", cx - 84, cy + 110, 168, 28, tr("进入作者编辑模式"), STYLE_GOLD, true);
        }
        if (editMode) {
            g.drawCenteredString(font, hint, cx, cy + 112, C_DIM);
        }
    }

    private void drawSigil(GuiGraphics g, int cx, int cy) {
        fillCircle(g, cx, cy, 44, 0x22B79BFF);
        fillCircle(g, cx, cy, 36, 0xE60E0B1A);
        fillCircle(g, cx, cy, 34, 0xFF6C56B8);
        fillCircle(g, cx, cy, 32, 0xFF0D0A18);
        drawGem(g, cx - 27, cy + 21, 3, C_CYAN);
        drawGem(g, cx + 25, cy - 19, 3, C_GOLD);
        drawGem(g, cx + 20, cy + 25, 2, C_ACCENT);
        drawItemIcon(g, "minecraft:amethyst_shard", cx, cy, 40);
    }

    private void drawConnections(GuiGraphics g, TalentTree tree) {
        for (TalentNode child : tree.talents) {
            float cx2 = nodeX(child);
            float cy2 = nodeY(child);
            for (Requirement req : child.requires) {
                TalentNode parent = tree.findNode(req.id);
                if (parent == null) continue;
                float cx1 = nodeX(parent);
                float cy1 = nodeY(parent);

                int parentRank = TalentClientState.rank(tree.id, parent.id);
                int childRank = TalentClientState.rank(tree.id, child.id);
                boolean satisfied = parentRank >= req.rank;
                boolean selected = parent.id.equals(nodeId) || child.id.equals(nodeId) || (linkMode && child.id.equals(linkSourceId));
                int color;
                if (childRank > 0) color = C_GOLD;
                else if (satisfied) color = C_CYAN;
                else color = 0xFF4E4768;
                if (linkMode && child.id.equals(linkSourceId)) color = 0xFF65D8FF;
                if (selected) color = lighten(color, 32);

                int thickness = selected ? 3 : 2;
                // Straight links between node centers; nodes are drawn afterwards, so
                // the ends are hidden under the icons.
                drawThickSegment(g, cx1, cy1, cx2, cy2, thickness + 2, 0x6608060F);
                drawThickSegment(g, cx1, cy1, cx2, cy2, thickness, color);
            }
        }
    }

    private void drawThickSegment(GuiGraphics g, float x0, float y0, float x1, float y1, int thickness, int color) {
        if ((color >>> 24) == 0) return;
        float dx = x1 - x0;
        float dy = y1 - y0;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length < 0.001f) return;
        int t = Math.max(1, thickness);
        g.pose().pushPose();
        g.pose().translate(x0, y0, 0f);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        g.fill(0, -(t / 2), Math.max(1, Math.round(length)), t - (t / 2), color);
        g.pose().popPose();
    }

    private float nodeX(TalentNode node) {
        return viewX() + viewW() / 2f + panX + (float) (node.x * GRID * zoom);
    }

    private float nodeY(TalentNode node) {
        return VIEW_Y + VIEW_H / 2f + panY + (float) (node.y * GRID * zoom);
    }

    private boolean prerequisitesMetState(TalentTree tree, TalentNode node) {
        if (node.requires != null && !node.requires.isEmpty()) {
            if (node.requireModeIsAny()) {
                boolean anyMet = false;
                for (Requirement req : node.requires) {
                    if (requirementMetState(tree, req)) {
                        anyMet = true;
                        break;
                    }
                }
                if (!anyMet) return false;
            } else {
                for (Requirement req : node.requires) {
                    if (!requirementMetState(tree, req)) return false;
                }
            }
        }
        if (blockingRequirementMetState(tree, node)) return false;
        if (node.triggerRequires != null && !node.triggerRequires.isEmpty()
                && !TalentClientState.triggerPrereqsMet(tree.id, node.id)) return false;
        return true;
    }

    private boolean requirementMetState(TalentTree tree, Requirement req) {
        if (req == null) return false;
        TalentNode target = tree.findNode(req.id);
        if (target == null) return false;
        return TalentClientState.rank(tree.id, target.id) >= req.rank;
    }

    /** True when at least one blocked_by entry is already satisfied and therefore locks the node. */
    private boolean blockingRequirementMetState(TalentTree tree, TalentNode node) {
        if (node.blockedBy == null || node.blockedBy.isEmpty()) return false;
        for (Requirement req : node.blockedBy) {
            if (requirementMetState(tree, req)) return true;
        }
        return false;
    }

    private void drawNodes(GuiGraphics g, TalentTree tree, float mx, float my) {
        for (TalentNode node : tree.talents) {
            float cx = nodeX(node);
            float cy = nodeY(node);
            float r = NODE_R * zoom;
            if (cx + r + 50 < viewX() || cx - r - 50 > viewX() + viewW()
                    || cy + r + 34 < VIEW_Y || cy - r - 34 > VIEW_Y + VIEW_H) continue;
            drawNode(g, tree, node, cx, cy, r, mx, my);
        }
    }

    private void drawNode(GuiGraphics g, TalentTree tree, TalentNode node, float cx, float cy, float r, float mx, float my) {
        int rank = TalentClientState.rank(tree.id, node.id);
        boolean owned = rank > 0;
        boolean maxed = node.maxRank > 0 && rank >= node.maxRank;
        boolean prereq = prerequisitesMetState(tree, node);
        boolean canLearn = !maxed && prereq && TalentClientState.points(tree.id) >= node.cost;
        boolean selected = node.id.equals(nodeId);
        boolean linkSource = linkMode && node.id.equals(linkSourceId);
        boolean isPrereqOfSource = false;
        if (linkMode && linkSourceId != null) {
            TalentNode src = tree.findNode(linkSourceId);
            if (src != null && src.requirementFor(node.id) != null) isPrereqOfSource = true;
        }

        int theme;
        if (owned) theme = C_GOLD;
        else if (!prereq) theme = 0xFF4C4667;
        else if (canLearn) theme = C_CYAN;
        else theme = 0xFF9D89D9;
        ResourceLocation nodeTexture = node.texture != null && !node.texture.isBlank()
                ? ResourceLocation.tryParse(node.texture.trim()) : null;
        if (nodeTexture == null) {
            nodeTexture = owned ? NODE_TEX_OWNED
                    : (!prereq ? NODE_TEX_LOCKED : (canLearn ? NODE_TEX_LEARNABLE : NODE_TEX_AVAILABLE));
        }

        boolean hovered = in(mx, my, cx - r - 5, cy - r - 5, (r + 5) * 2, (r + 5) * 2)
                && mx >= viewX() && mx <= viewX() + viewW() && my >= VIEW_Y && my <= VIEW_Y + VIEW_H;

        g.pose().pushPose();
        g.pose().translate(cx, cy, 0f);
        g.pose().scale(zoom, zoom, 1f);

        if (!fastRendering && (owned || canLearn || selected || linkSource)) {
            fillCircle(g, 0, 0, NODE_R + 7, withAlpha(theme, 0x1C));
            fillCircle(g, 0, 0, NODE_R + 3, withAlpha(theme, 0x28));
        }
        if (selected) fillCircle(g, 0, 0, NODE_R + 4, 0xFFFFFFFF);
        else if (linkSource) fillCircle(g, 0, 0, NODE_R + 4, C_GOLD);
        else if (isPrereqOfSource) fillCircle(g, 0, 0, NODE_R + 3, C_CYAN);
        else if (hovered) fillCircle(g, 0, 0, NODE_R + 3, 0x88FFFFFF);
        if (nodeTexture != null) {
            g.blit(nodeTexture, -32, -32, 0f, 0f, 64, 64, 64, 64);
        }

        ItemStack stack = iconStack(node.icon);
        if (!stack.isEmpty()) {
            float iconSize = 23.5f;
            g.pose().pushPose();
            g.pose().translate(-iconSize / 2f, -iconSize / 2f, 0f);
            g.pose().scale(iconSize / 16f, iconSize / 16f, 1f);
            g.renderItem(stack, 0, 0);
            g.pose().popPose();
        } else {
            String q = "?";
            g.drawString(font, q, -font.width(q) / 2, -4, C_MUTED, false);
        }

        if (node.maxRank > 1) {
            String rt = rank + "/" + node.maxRank;
            int tw = font.width(rt);
            int bw = Math.max(24, tw + 9);
            int by = NODE_R - 7;
            box(g, -bw / 2, by, bw, 12, 5, 0xFF171223, owned ? C_GOLD : theme);
            g.drawString(font, rt, -tw / 2, by + 2, owned ? C_GOLD : 0xFFE6DCFF, false);
        } else if (owned) {
            fillCircle(g, NODE_R - 8, -NODE_R + 8, 5, C_GOLD);
        } else if (canLearn) {
            fillCircle(g, NODE_R - 8, -NODE_R + 8, 7, C_CYAN);
            String plus = "+";
            g.drawString(font, plus, NODE_R - 8 - font.width(plus) / 2, -NODE_R + 8 - 4, 0xFF08202B, false);
        }

        g.pose().popPose();

        // Node name label below the circle when selected, hovered, or zoomed in enough.
        if (selected || hovered || zoom >= 0.85f) {
            String label = trimToWidth(loc(node.name == null || node.name.isBlank() ? node.id : node.name), 122);
            int tw = font.width(label);
            int ty = Math.round(cy + r + 6);
            g.drawString(font, label, Math.round(cx - tw / 2f), ty,
                    selected ? C_TEXT : (owned ? 0xFFEBD8B4 : (prereq ? 0xFFDCD3F1 : C_DIM)), true);
        }

        hits.put("node:" + tree.id + ":" + node.id,
                new Hit(cx - r - 5, cy - r - 5, (r + 5) * 2, (r + 5) * 2));
    }

    private static final int STYLE_CYAN_ACTIVE = 5;

    private void drawContextMenu(GuiGraphics g, float mx, float my) {
        TalentTree tree = curTree();
        TalentNode node = tree == null ? null : tree.findNode(contextMenuNodeId);
        if (node == null) {
            contextMenuNodeId = null;
            return;
        }
        int w = 124, h = 52;
        int x = clampInt(Math.round(contextMenuX), 4, VW - w - 4);
        int y = clampInt(Math.round(contextMenuY), 4, VH - h - 4);
        box(g, x, y, w, h, 6, 0xFF171223, 0xFF7F6BBE);
        hits.put("ctx:bg", new Hit(x, y, w, h));
        g.drawString(font, trimToWidth(nodeName(node.id), w - 16), x + 8, y + 6, C_MUTED, false);
        actionButton(g, mx, my, "ctx:link", x + 4, y + 18, w - 8, 28, tr("连接前置"), STYLE_PRIMARY, true);
    }

    private void drawBottomHint(GuiGraphics g) {
        g.drawString(font, tr("拖动空白处平移 · 滚轮缩放 · 点击节点查看详情"),
                viewX() + 12, VIEW_Y + VIEW_H - 16, C_DIM, false);
    }

    private void drawEditHint(GuiGraphics g) {
        g.drawString(font, tr("右键空白处新建 · 右键节点连接前置"),
                viewX() + 12, VIEW_Y + VIEW_H - 16, C_DIM, false);
    }

    private void drawZoomControls(GuiGraphics g, float mx, float my, int zx, int y) {
        actionButton(g, mx, my, "fit", zx, y, 42, 22, tr("居中"), STYLE_GHOST, true);
        actionButton(g, mx, my, "zoom_out", zx + 46, y, 22, 22, "-", STYLE_GHOST, true);
        actionButton(g, mx, my, "zoom_in", zx + 72, y, 22, 22, "+", STYLE_GHOST, true);
    }

    private void drawLinkBanner(GuiGraphics g) {
        String text;
        if (linkSourceId == null) {
            text = tr("连接模式：点击一个节点作为「子天赋」；右键或 Esc 结束");
        } else {
            text = tr("连接模式：为「%s」点选前置（可多选）；再点源节点、右键或 Esc 结束",
                    trimToWidth(nodeName(linkSourceId), 70));
        }
        text = trimToWidth(text, viewW() - 64);
        int w = font.width(text) + 20;
        int x = viewX() + (viewW() - w) / 2;
        int y = VIEW_Y + 9;
        box(g, x, y, w, 20, 6, 0xF2151226, C_CYAN);
        g.drawString(font, text, x + 10, y + 6, C_CYAN, false);
    }

    // ===========================================================================================
    // Rendering — details / editor panel
    // ===========================================================================================

    /** Independent floating window listing every talent this player has already learned. */
    private void drawAcquiredWindow(GuiGraphics g, float mx, float my) {
        int x = ACQ_X, y = ACQ_Y, w = ACQ_W, h = ACQ_H;
        box(g, x, y, w, h, 10, 0xFF14101F, 0xFF6C56B8);
        hits.put("acquired:bg", new Hit(x, y, w, h));
        g.drawString(font, tr("已获得天赋"), x + 14, y + 10, C_GOLD, true);

        int acquiredCount = 0;
        int totalRanks = 0;
        for (TalentTree tree : dataset.trees) {
            for (TalentNode node : tree.talents) {
                int r = TalentClientState.rank(tree.id, node.id);
                if (r > 0) {
                    acquiredCount++;
                    totalRanks += r;
                }
            }
        }
        actionButton(g, mx, my, "acquired:close", x + w - 30, y + 6, 20, 20, "×", STYLE_GHOST, true);
        String summary = tr("已获得 %s 个 · 共 %s 级", acquiredCount, totalRanks);
        g.drawString(font, summary, x + w - 40 - font.width(summary), y + 11, C_DIM, false);
        g.fill(x + 12, y + 28, x + w - 12, y + 29, 0x662E2745);

        int top = y + 36;
        int bottom = y + h - 12;
        if (acquiredCount == 0) {
            acquiredMaxScroll = 0;
            acquiredScroll = 0;
            g.drawCenteredString(font, tr("还没有获得任何天赋。"), x + w / 2, top + 82, C_MUTED);
            g.drawCenteredString(font, tr("学习天赋后，它们会列在这里。"), x + w / 2, top + 100, C_DIM);
            return;
        }

        int contentH = 0;
        boolean firstSection = true;
        for (TalentTree tree : dataset.trees) {
            int learned = 0;
            for (TalentNode node : tree.talents) if (TalentClientState.rank(tree.id, node.id) > 0) learned++;
            if (learned == 0) continue;
            if (!firstSection) contentH += 6;
            contentH += 20 + learned * 22;
            firstSection = false;
        }
        int availableH = Math.max(1, bottom - top);
        acquiredMaxScroll = Math.max(0, contentH - availableH);
        acquiredScroll = clampInt(acquiredScroll, 0, acquiredMaxScroll);

        int sx1 = Math.round(uiOffX + (x + 6) * uiScale);
        int sy1 = Math.round(uiOffY + top * uiScale);
        int sx2 = Math.round(uiOffX + (x + w - 8) * uiScale);
        int sy2 = Math.round(uiOffY + bottom * uiScale);
        g.enableScissor(sx1, sy1, sx2, sy2);
        int cy = top - acquiredScroll;
        firstSection = true;
        for (TalentTree tree : dataset.trees) {
            int learned = 0;
            for (TalentNode node : tree.talents) if (TalentClientState.rank(tree.id, node.id) > 0) learned++;
            if (learned == 0) continue;
            if (!firstSection) cy += 6;
            drawItemIcon(g, tree.icon, x + 24, cy + 10, 14);
            String tname = loc(tree.name == null || tree.name.isBlank() ? tree.id : tree.name);
            g.drawString(font, trimToWidth(tname, w - 180), x + 38, cy + 6, C_ACCENT, true);
            String count = tr("%s / %s 已学", learned, tree.talents.size());
            g.drawString(font, count, x + w - 24 - font.width(count), cy + 6, C_DIM, false);
            cy += 20;
            for (TalentNode node : tree.talents) {
                int r = TalentClientState.rank(tree.id, node.id);
                if (r <= 0) continue;
                drawItemIcon(g, node.icon, x + 30, cy + 10, 12);
                String name = loc(node.name == null || node.name.isBlank() ? node.id : node.name);
                g.drawString(font, trimToWidth(name, w - 138), x + 44, cy + 6, C_TEXT, false);
                String rankText = r + " / " + Math.max(1, node.maxRank);
                g.drawString(font, rankText, x + w - 24 - font.width(rankText), cy + 6, C_GOLD, false);
                cy += 22;
            }
            firstSection = false;
        }
        g.disableScissor();

        if (acquiredMaxScroll > 0) {
            int trackX = x + w - 7;
            int trackH = bottom - top;
            int thumbH = Math.max(16, trackH * availableH / Math.max(1, contentH));
            int thumbY = top + (trackH - thumbH) * acquiredScroll / acquiredMaxScroll;
            g.fill(trackX, top, trackX + 2, bottom, 0x55241E38);
            g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, C_ACCENT_DEEP);
        }
    }

    private void drawDetailPanel(GuiGraphics g, float mx, float my) {
        int x = DETAIL_X, y = detailTop(), w = DETAIL_W, h = detailHeight();
        box(g, x, y, w, h, 10, 0xF514101F, C_PANEL_BORDER);
        hits.put("detail_bg", new Hit(x, y, w, h));
        int tx = x + 12;
        g.drawString(font, editMode ? tr("作者编辑") : tr("天赋详情"), tx, y + 9, C_GOLD, true);
        if (editMode) {
            int bx = tx + 84;
            actionButton(g, mx, my, "save", bx, y + 5, 50, 20,
                    savePending ? tr("保存中") : tr("保存"), STYLE_GOLD, !savePending);
            actionButton(g, mx, my, "discard", bx + 56, y + 5, 50, 20, tr("放弃"), STYLE_DANGER, true);
            int sx = bx + 112;
            int statusEnd;
            if (savePending) {
                String status = tr("写入中…");
                g.drawString(font, status, sx, y + 11, C_ACCENT, false);
                statusEnd = sx + font.width(status);
            } else if (dirty) {
                String status = tr("未保存");
                fillCircle(g, sx + 3, y + 15, 3, C_RED);
                g.drawString(font, status, sx + 10, y + 11, C_RED, false);
                statusEnd = sx + 10 + font.width(status);
            } else {
                String status = tr("已同步");
                g.drawString(font, status, sx, y + 11, C_DIM, false);
                statusEnd = sx + font.width(status);
            }
            String tip = tr("右键空白处新建 · 右键节点连接前置");
            int hideX = x + w - 32;
            int tipX = statusEnd + 18;
            if (hideX - 12 - tipX > 40) {
                g.drawString(font, trimToWidth(tip, hideX - 12 - tipX), tipX, y + 11, C_DIM, false);
            }
        }
        // A distinct id from the header's toggle is required: hits are ordered by first
        // insertion, and sharing the id would let the drawer background shadow the header.
        actionButton(g, mx, my, "close_detail", x + w - 32, y + 5, 22, 20, "×", STYLE_GHOST, true);
        g.fill(tx, y + 30, x + w - 12, y + 31, 0x662E2745);
        if (editMode) {
            drawEditorPanel(g, mx, my);
        } else {
            drawPlayerPanel(g, mx, my);
        }
    }

    private void drawPlayerPanel(GuiGraphics g, float mx, float my) {
        TalentTree tree = curTree();
        TalentNode node = curNode();
        if (tree == null || node == null) {
            drawOverview(g, mx, my);
            return;
        }
        int top = detailContentTop();
        int bottom = detailContentBottom();

        boolean needs = prerequisitesMetState(tree, node);
        boolean blockedNow = blockingRequirementMetState(tree, node);
        int rank = TalentClientState.rank(tree.id, node.id);
        int maxRank = Math.max(1, node.maxRank);
        boolean maxed = rank >= maxRank;
        boolean affordable = TalentClientState.points(tree.id) >= node.cost;
        int theme = rank > 0 ? C_GOLD : (needs ? (affordable ? C_CYAN : C_ACCENT) : 0xFF625B7D);

        int frameX = DETAIL_X + 12;
        int leftW = 244;
        int frameY = top + 2;
        box(g, frameX, frameY, 46, 46, 8, 0xFF0E0B18, theme);
        drawItemIcon(g, node.icon, frameX + 23, frameY + 23, 28);

        int nameX = frameX + 56;
        int nameW = leftW - 56;
        String name = loc(node.name == null || node.name.isBlank() ? node.id : node.name);
        List<String> nameLines = wrapLines(name, nameW);
        int ny = frameY + 1;
        int nameShown = Math.min(2, nameLines.size());
        for (int i = 0; i < nameShown; i++) {
            String line = nameLines.get(i);
            if (i == nameShown - 1 && nameLines.size() > 2) line = trimToWidth(line + "…", nameW);
            g.drawString(font, line, nameX, ny, C_TEXT, true);
            ny += 10;
        }
        String state;
        int stateColor;
        if (maxed) {
            state = maxRank > 1 ? tr("已满级 · %s/%s", rank, maxRank) : tr("已满级");
            stateColor = C_GOLD;
        } else if (rank > 0) {
            state = tr("已习得 · %s/%s 级", rank, maxRank);
            stateColor = C_GOLD;
        } else if (!needs) {
            state = blockedNow ? tr("未解锁 · 已被封锁") : tr("未解锁 · 前置未满足");
            stateColor = blockedNow ? 0xFFE0A0AC : 0xFFA99BC4;
        } else if (!affordable) {
            state = tr("可学习 · 天赋点不足");
            stateColor = C_ACCENT;
        } else {
            state = tr("可以学习");
            stateColor = C_CYAN;
        }
        g.drawString(font, trimToWidth(state, nameW), nameX, ny + 2, stateColor, false);
        g.drawString(font, trimToWidth(tr("ID：%s", node.id), leftW), frameX, frameY + 56, C_DIM, false);

        List<DLine> lines = new ArrayList<>();
        int midX = PLAYER_DETAILS_X;
        int midW = PLAYER_DETAILS_W;
        int displayRank = rank > 0 ? rank : 1;
        String effectHeading = tr("效果描述");
        if (maxRank > 1) {
            effectHeading = rank > 0 ? tr("效果描述 · 当前 %s 级", rank) : tr("效果描述 · 首级效果");
        }
        lines.add(new DLine(effectHeading, C_ACCENT, 0, 0));
        if (node.effectDescription != null && !node.effectDescription.isBlank()) {
            addWrapped(lines, loc(node.effectDescription), midW, 0xFFE3DBF7, 0, 0);
        } else if (node.effects.isEmpty()) {
            lines.add(new DLine(tr("无效果（仅作节点 / 前置）"), C_DIM, 0, 0));
        } else {
            for (TalentEffect effect : node.effects) {
                for (String text : describeEffect(effect, displayRank)) {
                    lines.add(new DLine(trimToWidth(text, midW - 10), 0xFFE3DBF7, C_GOLD, 0));
                }
            }
        }

        if (node.description != null && !node.description.isEmpty()) {
            lines.add(new DLine(tr("作者描述"), C_ACCENT, 0, 6));
            List<String> desc = new ArrayList<>();
            for (String para : node.description) desc.addAll(wrapLines(loc(para), midW));
            for (String line : desc) lines.add(new DLine(line, 0xFFE3DBF7, 0, 0));
        }

        int availableH = Math.max(1, bottom - top);
        int totalH = 0;
        for (DLine line : lines) totalH += line.gap + 10;
        detailContentHeight = totalH;
        detailMaxScroll = Math.max(0, totalH - availableH);
        detailScroll = clampInt(detailScroll, 0, detailMaxScroll);
        int sx1 = Math.round(uiOffX + midX * uiScale);
        int sy1 = Math.round(uiOffY + top * uiScale);
        int sx2 = Math.round(uiOffX + (midX + midW) * uiScale);
        int sy2 = Math.round(uiOffY + bottom * uiScale);
        g.enableScissor(sx1, sy1, sx2, sy2);
        int ly = top - detailScroll;
        for (DLine line : lines) {
            ly += line.gap;
            if (ly + 10 > top && ly < bottom) {
                if (line.bullet != 0) fillCircle(g, midX + 3, ly + 4, 2, line.bullet);
                int tx = midX + (line.bullet != 0 ? 10 : 0);
                g.drawString(font, trimToWidth(line.text, midX + midW - tx), tx, ly, line.color, false);
            }
            ly += 10;
        }
        g.disableScissor();
        if (detailMaxScroll > 0) {
            int trackX = midX + midW + 4;
            int thumbH = Math.max(16, availableH * availableH / Math.max(1, totalH));
            int thumbY = top + (availableH - thumbH) * detailScroll / Math.max(1, detailMaxScroll);
            g.fill(trackX, top, trackX + 2, bottom, 0x55241E38);
            g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, C_ACCENT_DEEP);
        }

        int rightX = DETAIL_X + 612;
        int rightW = DETAIL_X + DETAIL_W - 12 - rightX;
        List<DLine> pre = new ArrayList<>();
        boolean hasRequires = node.requires != null && !node.requires.isEmpty();
        boolean hasTriggers = node.triggerRequires != null && !node.triggerRequires.isEmpty();
        boolean hasBlocked = node.blockedBy != null && !node.blockedBy.isEmpty();
        String preHeading = tr("普通前置条件");
        if (hasRequires) {
            preHeading += " · " + (node.requireModeIsAny() ? tr("任意满足一个") : tr("全部满足"));
        }
        pre.add(new DLine(preHeading, C_ACCENT, 0, 0));
        if (!hasRequires && !hasTriggers && !hasBlocked) {
            pre.add(new DLine(tr("无（起点天赋）"), C_DIM, 0, 0));
        } else {
            if (hasRequires) {
                for (Requirement req : node.requires) {
                    TalentNode target = tree.findNode(req.id);
                    if (target == null) {
                        pre.add(new DLine(trimToWidth(tr("缺失的前置：%s", req.id), rightW), C_RED, C_RED, 0));
                        continue;
                    }
                    int tr = TalentClientState.rank(tree.id, target.id);
                    boolean ok = tr >= req.rank;
                    String tname = loc(target.name == null || target.name.isBlank() ? target.id : target.name);
                    String suffix = req.rank > 1 ? tr(" · 需 %s 级", req.rank) : "";
                    pre.add(new DLine(trimToWidth(tname + suffix + "  (" + tr + "/" + req.rank + ")", rightW - 10),
                            ok ? C_TEXT : 0xFFDAB6BE, ok ? C_GREEN : C_RED, 0));
                }
            }
            if (hasTriggers) {
                boolean triggersOk = TalentClientState.triggerPrereqsMet(tree.id, node.id);
                pre.add(new DLine(tr("触发器前置") + " · " + (triggersOk ? tr("已满足") : tr("未满足")),
                        triggersOk ? C_GREEN : C_RED, 0, hasRequires ? 4 : 0));
                for (TalentTrigger trigger : node.triggerRequires) {
                    pre.add(new DLine(trimToWidth(triggerSummary(trigger), rightW - 10),
                            triggersOk ? 0xFFDCD3F1 : 0xFFDAB6BE, 0, 0));
                }
            }
            if (hasBlocked) {
                pre.add(new DLine(tr("封锁前置") + " · " + (blockedNow ? tr("已触发封锁") : tr("未触发封锁")),
                        blockedNow ? C_RED : C_ACCENT, 0, (hasRequires || hasTriggers) ? 4 : 0));
                for (Requirement req : node.blockedBy) {
                    TalentNode target = tree.findNode(req.id);
                    if (target == null) {
                        pre.add(new DLine(trimToWidth(tr("缺失的封锁前置：%s", req.id), rightW), C_RED, C_RED, 0));
                        continue;
                    }
                    int tr = TalentClientState.rank(tree.id, target.id);
                    boolean triggered = tr >= req.rank;
                    String tname = loc(target.name == null || target.name.isBlank() ? target.id : target.name);
                    String suffix = req.rank > 1 ? tr(" · 需 %s 级", req.rank) : "";
                    pre.add(new DLine(trimToWidth(tname + suffix + "  (" + tr + "/" + req.rank + ")", rightW - 10),
                            triggered ? 0xFFFFB6C1 : 0xFFB9B0D0, triggered ? C_RED : 0xFF6E6888, 0));
                }
            }
        }
        renderLines(g, pre, rightX, top, rightX + rightW, bottom);

        int buttonY = bottom - 28;
        if (maxed) {
            actionButton(g, mx, my, "learn", frameX, buttonY, leftW, 28,
                    maxRank > 1 ? tr("已满级 · %s/%s", rank, maxRank) : tr("已习得"), STYLE_GOLD, false);
        } else if (!needs) {
            actionButton(g, mx, my, "learn", frameX, buttonY, leftW, 28, tr("前置未满足"), STYLE_PRIMARY, false);
        } else if (!affordable) {
            actionButton(g, mx, my, "learn", frameX, buttonY, leftW, 28,
                    tr("天赋点不足（需要 %s 点）", node.cost), STYLE_PRIMARY, false);
        } else {
            String cost = node.cost == 0 ? tr("免费") : tr("消耗 %s 点", node.cost);
            String label = rank > 0 ? tr("提升等级 · %s", cost) : tr("学习天赋 · %s", cost);
            actionButton(g, mx, my, "learn", frameX, buttonY, leftW, 28, label, STYLE_GOLD, true);
        }
    }

    private void drawOverview(GuiGraphics g, float mx, float my) {
        TalentTree tree = curTree();
        int x = DETAIL_X + 12;
        int top = detailContentTop();
        int bottom = detailContentBottom();
        if (tree == null && dataset.trees.isEmpty()) {
            g.drawString(font, tr("天赋树框架已就绪"), x, top, C_TEXT, true);
            List<DLine> lines = new ArrayList<>();
            addWrapped(lines, tr("这里还没有任何天赋内容。整合包作者可以点击「作者编辑」，用可视化面板创建天赋页与节点，并把数据保存到数据包（目录 talentatlas_editor）。"),
                    620, C_MUTED, 0, 0);
            lines.add(new DLine("", C_TEXT, 0, 4));
            lines.add(new DLine(tr("玩家提示"), C_ACCENT, 0, 0));
            addWrapped(lines, tr("· 学习天赋需要该页的天赋点；作者可在「点数获取」里配置获取规则，或由整合包通过指令发放。"), 620, 0xFFDAD2EE, 0, 0);
            addWrapped(lines, tr("· 点击已配置的节点可在下方详情浮窗查看。"), 620, 0xFFDAD2EE, 0, 0);
            renderLines(g, lines, x, top + 18, x + 630, bottom + 9);
            return;
        }
        if (tree == null) {
            g.drawString(font, tr("请从顶部「天赋页」浮条选择一个天赋页。"), x, top, C_MUTED, false);
            return;
        }
        int leftW = 250;
        int frameY = top + 2;
        box(g, x, frameY, 44, 44, 8, 0xFF0E0B18, C_ACCENT_DEEP);
        drawItemIcon(g, tree.icon, x + 22, frameY + 22, 26);
        String tname = loc(tree.name == null || tree.name.isBlank() ? tree.id : tree.name);
        List<String> nl = wrapLines(tname, leftW - 54);
        int ty = frameY + 2;
        for (int i = 0; i < Math.min(2, nl.size()); i++) {
            g.drawString(font, nl.get(i), x + 52, ty, C_TEXT, true);
            ty += 10;
        }
        g.drawString(font, tree.id, x + 52, ty + 2, C_DIM, false);

        int owned = ownedCount(tree);
        int sy = frameY + 56;
        g.drawString(font, tr("已学节点  %s / %s", owned, tree.talents.size()), x, sy, C_TEXT, false);
        g.drawString(font, tr("本页可用天赋点  %s", TalentClientState.points(tree.id)), x, sy + 12, C_TEXT, false);
        g.drawString(font, tr("本页已投入点数  %s", TalentClientState.spent(tree.id)), x, sy + 24, C_TEXT, false);

        int rightX = x + leftW + 24;
        int rightW = DETAIL_X + DETAIL_W - 12 - rightX;
        List<DLine> lines = new ArrayList<>();
        if (tree.description != null && !tree.description.isBlank()) {
            addWrapped(lines, loc(tree.description), rightW, 0xFFDCD3F1, 0, 0);
            lines.add(new DLine("", C_TEXT, 0, 5));
        }
        lines.add(new DLine(tr("操作提示"), C_ACCENT, 0, 0));
        addWrapped(lines, tr("· 点击节点查看名称、效果、前置与学习按钮。"), rightW, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 拖动空白处平移，滚轮缩放，点顶部的「居中」恢复视图。"), rightW, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 学习后节点会亮起；多级天赋可继续点击升级。"), rightW, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 顶部的「重置天赋」可返还全部已投入的点数。"), rightW, C_MUTED, 0, 0);
        renderLines(g, lines, rightX, top, rightX + rightW, bottom + 9);
    }

    private void drawEditorPanel(GuiGraphics g, float mx, float my) {
        TalentTree tree = curTree();
        TalentNode node = curNode();
        if (tree == null) {
            g.drawString(font, tr("请展开顶部「天赋页」浮条，再点「+ 新建天赋页」。"),
                    DETAIL_X + 12, detailContentTop() + 2, C_MUTED, false);
            return;
        }
        if (node == null) {
            drawPageEditor(g, mx, my, tree);
        } else {
            drawNodeEditor(g, mx, my, tree, node);
        }
    }

    private void drawPageEditor(GuiGraphics g, float mx, float my, TalentTree tree) {
        detailScroll = 0;
        detailMaxScroll = 0;
        detailContentHeight = 0;
        int x = EDIT_COL1_X;
        int w = EDIT_COL1_W;
        int y = detailContentTop();
        g.drawString(font, tr("页 ID：%s", tree.id), x, y, C_DIM, false);
        y += 16;
        drawLabel(g, tr("名称"), x, y + 5);
        drawField(g, mx, my, "tree.name", x + 42, y, w - 42, 18);
        y += 24;
        drawLabel(g, tr("图标"), x, y + 5);
        drawField(g, mx, my, "tree.icon", x + 42, y, w - 42 - 44, 18);
        actionButton(g, mx, my, "pick_icon_tree", x + w - 40, y, 40, 18,
                tr("选择"), STYLE_GHOST, true);
        y += 24;
        drawLabel(g, tr("简介"), x, y + 5);
        drawField(g, mx, my, "tree.desc", x + 42, y, w - 42, 18);
        y += 26;

        int gx = EDIT_COL2_X;
        int gw = DETAIL_X + DETAIL_W - 12 - gx;
        List<DLine> lines = new ArrayList<>();
        lines.add(new DLine(tr("编辑指南"), C_ACCENT, 0, 0));
        addWrapped(lines, tr("· 点选画布上的节点，可在下方编辑浮窗中修改它的名称、图标、图形、消耗、等级、描述与效果。"), gw, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 顶栏「点数获取」可配置当前天赋页的专属得分规则；每个天赋页的点数彼此独立。选中节点后点「触发前置」可添加触发前置。"), gw, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 效果列内容较多时，把鼠标移到效果列上滚动滚轮；效果用可视化卡片编辑，高级作者可用「效果 JSON」。"), gw, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 在画布空白处右键，会在最近的网格位置创建新天赋节点。"), gw, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 在节点上右键选「连接前置」，再左键依次点选它的前置节点；可多选，再点源节点、右键或 Esc 结束。"), gw, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 拖动节点会吸附到粗网格；X/Y 坐标以整格为单位，也可在下方手动输入。"), gw, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 点「保存」会把整份数据集写入存档数据包 talentatlas_editor，并立刻同步给在线玩家。"), gw, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 「放弃」会丢弃本次未保存的修改并退出编辑。"), gw, C_MUTED, 0, 0);
        renderLines(g, lines, gx, detailContentTop(), gx + gw, DETAIL_BOTTOM - 12);
        if (!TalentClientState.errors.isEmpty()) {
            g.drawString(font, tr("数据文件有错误"), gx, DETAIL_BOTTOM - 20, C_RED, false);
        }
    }

    private void drawNodeEditor(GuiGraphics g, float mx, float my, TalentTree tree, TalentNode node) {
        int top = detailContentTop();
        int bottom = detailContentBottom();
        int c1x = EDIT_COL1_X, c1w = EDIT_COL1_W;
        int c2x = EDIT_COL2_X, c2w = EDIT_COL2_W;
        int c3x = EDIT_COL3_X, c3w = EDIT_COL3_W;

        // Column 1: node identity, frame, economics and coordinates.
        int y = top;
        g.drawString(font, tr("ID：%s", node.id), c1x, y, C_DIM, false);
        y += 16;
        drawLabel(g, tr("名称"), c1x, y + 5);
        drawField(g, mx, my, "node.name", c1x + 40, y, c1w - 40, 18);
        y += 24;
        drawLabel(g, tr("图标"), c1x, y + 5);
        int chooseW = 40;
        drawField(g, mx, my, "node.icon", c1x + 40, y, c1w - 40 - chooseW - 4, 18);
        actionButton(g, mx, my, "pick_icon_node", c1x + c1w - chooseW, y, chooseW, 18,
                tr("选择"), STYLE_GHOST, true);
        y += 24;
        drawLabel(g, tr("贴图"), c1x, y + 5);
        drawField(g, mx, my, "node.texture", c1x + 40, y, c1w - 40, 18);
        y += 24;
        drawLabel(g, tr("消耗"), c1x, y + 5);
        drawField(g, mx, my, "node.cost", c1x + 34, y, 46, 18);
        drawLabel(g, tr("等级"), c1x + 92, y + 5);
        drawField(g, mx, my, "node.maxRank", c1x + 126, y, c1w - 126, 18);
        y += 24;
        drawLabel(g, "X", c1x, y + 5);
        drawField(g, mx, my, "node.x", c1x + 14, y, 52, 18);
        drawLabel(g, "Y", c1x + 76, y + 5);
        drawField(g, mx, my, "node.y", c1x + 92, y, 52, 18);
        boolean armed = node.id.equals(deleteArmedFor);
        actionButton(g, mx, my, "delete_node", c1x, bottom - 28, c1w, 28,
                armed ? tr("再次点击确认删除") : tr("删除此天赋"), STYLE_DANGER, true);

        // Column 2: descriptions and prerequisites.
        y = top;
        drawLabel(g, tr("效果描述"), c2x, y + 5);
        y += 13;
        drawField(g, mx, my, "node.effectDesc", c2x, y, c2w, 18);
        y += 24;
        drawLabel(g, tr("作者描述"), c2x, y + 5);
        y += 13;
        drawField(g, mx, my, "node.desc0", c2x, y, c2w, 18);
        y += 20;
        drawField(g, mx, my, "node.desc1", c2x, y, c2w, 18);
        y += 20;
        drawField(g, mx, my, "node.desc2", c2x, y, c2w, 18);
        y += 24;
        drawLabel(g, tr("前置"), c2x, y + 5);
        actionButton(g, mx, my, "toggle_require_mode", c2x + c2w - 244, y - 1, 136, 18,
                node.requireModeIsAny() ? tr("普通前置：任意一个") : tr("普通前置：全部满足"),
                node.requireModeIsAny() ? STYLE_CYAN_ACTIVE : STYLE_GHOST, true);
        actionButton(g, mx, my, "edit_trigger_requires", c2x + c2w - 104, y - 1, 104, 18,
                tr("触发前置"), STYLE_GHOST, true);
        y += 21;
        List<DLine> pre = new ArrayList<>();
        boolean hasRequires = node.requires != null && !node.requires.isEmpty();
        boolean hasTriggers = node.triggerRequires != null && !node.triggerRequires.isEmpty();
        boolean hasBlocked = node.blockedBy != null && !node.blockedBy.isEmpty();
        if (!hasRequires && !hasTriggers && !hasBlocked) {
            addWrapped(pre, tr("无（起点天赋）。右键此节点选「连接前置」添加，或点「触发前置」添加触发器。"), c2w, C_DIM, 0, 0);
        } else {
            for (Requirement req : node.requires) {
                TalentNode target = tree.findNode(req.id);
                if (target == null) {
                    pre.add(new DLine(trimToWidth(tr("缺失：%s", req.id), c2w), C_RED, 0, 0));
                } else {
                    String nm = loc(target.name == null || target.name.isBlank() ? target.id : target.name);
                    String rankSuffix = req.rank > 1 ? tr(" · %s 级", req.rank) : "";
                    pre.add(new DLine(trimToWidth(tr("· %s%s", nm, rankSuffix), c2w), 0xFFDCD3F1, 0, 0));
                }
            }
            for (TalentTrigger trigger : node.triggerRequires) {
                pre.add(new DLine(trimToWidth(tr("触发：%s", triggerSummary(trigger)), c2w), 0xFFC8BEE6, 0, 0));
            }
            if (hasBlocked) {
                pre.add(new DLine(trimToWidth(tr("封锁前置（%s 项，已满足则不可继续学习）", node.blockedBy.size()), c2w),
                        0xFFFFA3B0, 0, 2));
                for (Requirement req : node.blockedBy) {
                    TalentNode target = tree.findNode(req.id);
                    if (target == null) {
                        pre.add(new DLine(trimToWidth(tr("缺失：%s", req.id), c2w), C_RED, 0, 0));
                    } else {
                        String nm = loc(target.name == null || target.name.isBlank() ? target.id : target.name);
                        String rankSuffix = req.rank > 1 ? tr(" · %s 级", req.rank) : "";
                        pre.add(new DLine(trimToWidth(tr("· %s%s", nm, rankSuffix), c2w), 0xFFFFB6C1, 0, 0));
                    }
                }
            }
        }
        renderLines(g, pre, c2x, y, c2x + c2w, bottom);

        // Column 3: effects, with its own clipped scroll region.
        g.drawString(font, tr("效果"), c3x, top + 5, C_ACCENT, true);
        int addW = 84, jsonW = 64;
        int addX = c3x + c3w - addW;
        int jsonX = addX - 4 - jsonW;
        actionButton(g, mx, my, "add_effect", addX, top, addW, 18,
                "+ " + tr("添加效果"), STYLE_PRIMARY, true);
        actionButton(g, mx, my, "edit_effects_json", jsonX, top, jsonW, 18,
                tr("效果 JSON"), STYLE_GHOST, true);
        int listTop = top + 24;
        int listBottom = bottom;
        detailScroll = clampInt(detailScroll, 0, Math.max(0, detailMaxScroll));
        hitClip = new int[]{listTop, listBottom};
        int sx1 = Math.round(uiOffX + c3x * uiScale);
        int sy1 = Math.round(uiOffY + listTop * uiScale);
        int sx2 = Math.round(uiOffX + (c3x + c3w) * uiScale);
        int sy2 = Math.round(uiOffY + listBottom * uiScale);
        g.enableScissor(sx1, sy1, sx2, sy2);
        int contentStart = listTop + 2;
        int ey = contentStart - detailScroll;
        int cardW = c3w - 8;
        if (node.effects.isEmpty()) {
            List<String> hint = wrapLines(tr("还没有效果。点「+ 添加效果」选择属性、标签或指令。"), cardW);
            for (String line : hint) {
                g.drawString(font, trimToWidth(line, cardW), c3x, ey, C_DIM, false);
                ey += 11;
            }
            ey += 4;
        } else {
            for (int i = 0; i < node.effects.size(); i++) {
                ey = drawEffectCard(g, mx, my, node, i, node.effects.get(i), c3x, ey, cardW);
                ey += 6;
            }
        }
        detailContentHeight = (ey + detailScroll) - contentStart;
        detailMaxScroll = Math.max(0, detailContentHeight - (listBottom - listTop - 2));
        if (scrollToNewEffect) {
            scrollToNewEffect = false;
            detailScroll = detailMaxScroll;
        }
        detailScroll = clampInt(detailScroll, 0, detailMaxScroll);
        hitClip = null;
        g.disableScissor();

        if (detailMaxScroll > 0) {
            int trackX = c3x + c3w - 3;
            int trackH = listBottom - listTop;
            int thumbH = Math.max(16, trackH * trackH / Math.max(1, detailContentHeight));
            int thumbY = listTop + (trackH - thumbH) * detailScroll / Math.max(1, detailMaxScroll);
            g.fill(trackX, listTop, trackX + 2, listBottom, 0x55241E38);
            g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, C_ACCENT_DEEP);
        }
    }

    private void pickerTrigger(GuiGraphics g, float mx, float my, String id, String title, String detail,
                               int x, int y, int w, int h, int titleColor) {
        boolean hover = in(mx, my, x, y, w, h);
        box(g, x, y, w, h, 4, hover ? 0xFF1B1630 : 0xFF0B0815, hover ? 0xFF64549A : 0xFF362D50);
        g.drawString(font, trimToWidth(title, w - 24), x + 7, y + 4, titleColor, false);
        if (detail != null && !detail.isEmpty()) {
            g.drawString(font, trimToWidth(detail, w - 24), x + 7, y + 15, C_DIM, false);
        }
        g.drawString(font, "▾", x + w - 12, y + 8, C_DIM, false);
        if (hitAllowed(x, y, w, h)) hits.put(id, new Hit(x, y, w, h));
    }

    /** Draws one visual effect card and returns the y coordinate immediately below it. */
    private int drawEffectCard(GuiGraphics g, float mx, float my, TalentNode node, int index,
                               TalentEffect effect, int x, int y, int w) {
        String type = effect.type == null ? "" : effect.type;
        boolean attr = TalentEffect.ATTRIBUTE.equals(type);
        boolean tag = TalentEffect.TAG.equals(type);
        boolean cmd = TalentEffect.COMMAND.equals(type);
        int h = attr ? 106 : tag ? 46 : cmd ? 68 : 50;
        box(g, x, y, w, h, 6, 0xC7100D1C, 0xFF3D3358);
        String label;
        int badgeColor;
        if (attr) { label = tr("属性"); badgeColor = C_CYAN; }
        else if (tag) { label = tr("标签"); badgeColor = C_GOLD; }
        else if (cmd) { label = tr("指令"); badgeColor = 0xFFFFA58F; }
        else { label = tr("未知效果"); badgeColor = C_DIM; }
        int lw = font.width(label);
        box(g, x + 6, y + 4, lw + 10, 14, 4, 0xFF171223, badgeColor);
        g.drawString(font, label, x + 11, y + 7, badgeColor, false);
        actionButton(g, mx, my, "delete_effect:" + index, x + w - 24, y + 4, 18, 14, "×", STYLE_GHOST, true);

        if (attr) {
            String id = effect.str("attribute", "");
            String name = id.isEmpty() ? tr("选择属性…") : attributeName(id);
            String detail = id.isEmpty() ? tr("点击搜索所有属性") : id;
            pickerTrigger(g, mx, my, "pick_attribute:" + index, name, detail,
                    x + 6, y + 22, w - 12, 30, id.isEmpty() ? C_MUTED : C_TEXT);
            String op = effect.str("operation", "add");
            int opW = (w - 12 - 8) / 3;
            int ox = x + 6;
            String[] ops = {"add", "multiply_base", "multiply_total"};
            String[] opLabels = {tr("加算"), tr("基础%"), tr("总值%")};
            for (int oi = 0; oi < 3; oi++) {
                actionButton(g, mx, my, "effop:" + index + ":" + ops[oi], ox, y + 56, opW, 18,
                        opLabels[oi], op.equals(ops[oi]) ? STYLE_CYAN_ACTIVE : STYLE_GHOST, true);
                ox += opW + 4;
            }
            int rowY = y + 82;
            drawLabel(g, tr("数值"), x + 6, rowY + 5);
            drawField(g, mx, my, "eff." + index + ".amount", x + 38, rowY, 76, 18);
            drawLabel(g, tr("每级"), x + 116, rowY + 5);
            drawField(g, mx, my, "eff." + index + ".perRank", x + 158, rowY, 74, 18);
        } else if (tag) {
            drawField(g, mx, my, "eff." + index + ".tag", x + 6, y + 22, w - 12, 18);
        } else if (cmd) {
            drawLabel(g, tr("执行指令"), x + 6, y + 27);
            drawField(g, mx, my, "eff." + index + ".command", x + 48, y + 22, w - 54, 18);
            drawLabel(g, tr("撤销指令"), x + 6, y + 49);
            drawField(g, mx, my, "eff." + index + ".revoke", x + 48, y + 44, w - 54, 18);
        } else {
            List<String> lines = wrapLines(tr("无法可视化该效果，请使用「效果 JSON」编辑：%s", type), w - 16);
            for (int li = 0; li < Math.min(2, lines.size()); li++) {
                g.drawString(font, trimToWidth(lines.get(li), w - 16), x + 8, y + 22 + li * 10, C_MUTED, false);
            }
        }
        return y + h;
    }

    private void drawLabel(GuiGraphics g, String label, int x, int y) {
        g.drawString(font, label, x, y, C_MUTED, false);
    }

    private void drawField(GuiGraphics g, float mx, float my, String key, int x, int y, int w, int h) {
        boolean active = key.equals(focused);
        boolean hover = in(mx, my, x, y, w, h);
        int border = active ? C_ACCENT : hover ? 0xFF64549A : 0xFF362D50;
        box(g, x, y, w, h, 4, 0xFF0B0815, border);
        int tx = x + 5;
        int ty = y + (h - 8) / 2;
        int innerW = w - 10;
        if (active) {
            drawActiveEdit(g, tx, ty, innerW, y, h);
        } else {
            String text = getFieldValue(key);
            if (text == null) text = "";
            if (text.isEmpty()) {
                String ph = placeholderFor(key);
                if (!ph.isEmpty()) g.drawString(font, ph, tx, ty, 0xAA5C5476, false);
            } else {
                g.drawString(font, trimToWidth(text.replace('\n', ' '), innerW), tx, ty, C_TEXT, false);
            }
        }
        if (hitAllowed(x, y, w, h)) hits.put("field:" + key, new Hit(x, y, w, h));
    }

    private String placeholderFor(String key) {
        if (key.equals(PICKER_SEARCH_FIELD)) return tr("搜索名称或 ID…");
        if (key.equals("node.effectDesc")) return tr("留空时按效果自动生成");
        if (key.startsWith("eff.")) {
            if (key.endsWith(".tag")) return "talentatlas:example";
            if (key.endsWith(".command")) return "say %player% unlocked a talent";
            if (key.endsWith(".revoke")) return tr("可留空");
            return "0";
        }
        if (key.startsWith("trig.")) {
            TalentTrigger trigger = triggerFieldAt(key);
            if (trigger == null) return "";
            if (key.endsWith(".target")) return triggerTargetPlaceholder(trigger.type);
            if (key.endsWith(".count")) return trigger.isPlayerLevel() ? "30" : trigger.isXp() ? "100" : "10";
            if (key.endsWith(".points")) return "1";
            return "";
        }
        if (key.endsWith(".name") || key.endsWith(".desc") || key.matches("node.desc[0-2]")) return tr("未填写");
        if (key.equals("node.texture")) return tr("默认圆形贴图");
        if (key.endsWith(".icon")) return "minecraft:book";
        return "";
    }

    private void drawActiveEdit(GuiGraphics g, int tx, int ty, int maxW, int boxY, int boxH) {
        int start = 0;
        while (start < cursor && font.width(editText.substring(start, cursor)) > maxW - 1) start++;
        int end = start;
        while (end < editText.length() && font.width(editText.substring(start, end + 1)) <= maxW) end++;

        if (selAnchor != cursor) {
            int lo = Math.max(start, Math.min(cursor, selAnchor));
            int hi = Math.min(end, Math.max(cursor, selAnchor));
            if (hi > lo) {
                int px1 = tx + font.width(editText.substring(start, lo));
                int px2 = tx + font.width(editText.substring(start, hi));
                g.fill(px1, boxY + 3, px2, boxY + boxH - 3, 0x806C56B8);
            }
        }
        g.drawString(font, editText.substring(start, end), tx, ty, C_TEXT, false);
        if ((Util.getMillis() / 500) % 2 == 0) {
            int cx = tx + font.width(editText.substring(start, Math.min(cursor, end)));
            g.fill(cx, boxY + 3, cx + 1, boxY + boxH - 3, C_TEXT);
        }
    }

    // ===========================================================================================
    // Effect descriptions / line rendering
    // ===========================================================================================

    private List<String> describeEffect(TalentEffect effect, int rank) {
        List<String> out = new ArrayList<>();
        switch (effect.type) {
            case TalentEffect.ATTRIBUTE -> {
                String name = attributeName(effect.str("attribute", "?"));
                double amount = effect.number("amount", 0.0);
                double per = effect.number("per_rank", 0.0);
                String op = effect.str("operation", "add");
                double value = amount + per * Math.max(0, rank - 1);
                String valueText;
                String suffix = "";
                if ("multiply_base".equals(op) || "multiply_total".equals(op)) {
                    valueText = signed(value * 100.0) + "%";
                    suffix = "multiply_total".equals(op) ? tr("（总值）") : tr("（基础值）");
                } else {
                    valueText = signed(value);
                }
                StringBuilder sb = new StringBuilder();
                sb.append(tr("%s %s%s", name, valueText, suffix));
                if (per != 0.0) {
                    String perText = ("multiply_base".equals(op) || "multiply_total".equals(op))
                            ? signed(per * 100.0) + "%" : signed(per);
                    sb.append(tr(" · 每级 %s", perText));
                }
                out.add(sb.toString());
            }
            case TalentEffect.TAG -> out.add(tr("授予标签：%s", effect.str("tag", "?")));
            case TalentEffect.COMMAND -> out.add(tr("执行联动指令：%s", effect.str("command", "?")));
            default -> out.add(tr("未知效果类型：%s（已忽略）", effect.type));
        }
        return out;
    }

    private String attributeName(String id) {
        try {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            Attribute attr = rl == null ? null : ForgeRegistries.ATTRIBUTES.getValue(rl);
            if (attr != null) {
                String key = attr.getDescriptionId();
                String name = Language.getInstance().getOrDefault(key, key);
                if (name != null && !name.isBlank()) return name;
            }
        } catch (Throwable ignored) {
        }
        return id;
    }

    private static String signed(double value) {
        String body = fmtAbs(value);
        return (value >= 0 ? "+" : "-") + body;
    }

    private static String fmtAbs(double value) {
        if (Math.abs(value) < 1e-9) return "0";
        try {
            return BigDecimal.valueOf(Math.abs(value)).stripTrailingZeros().toPlainString();
        } catch (Exception e) {
            return java.math.BigDecimal.valueOf(Math.abs(value)).toPlainString();
        }
    }

    private static final class DLine {
        final String text;
        final int color;
        final int bullet;
        final int gap;

        DLine(String text, int color, int bullet, int gap) {
            this.text = text;
            this.color = color;
            this.bullet = bullet;
            this.gap = gap;
        }
    }

    private void addWrapped(List<DLine> out, String text, int maxW, int color, int bullet, int gap) {
        List<String> wrapped = wrapLines(text == null ? "" : text, maxW);
        if (wrapped.isEmpty()) {
            out.add(new DLine("", color, bullet, gap));
            return;
        }
        for (int i = 0; i < wrapped.size(); i++) {
            out.add(new DLine(wrapped.get(i), color, i == 0 ? bullet : 0, i == 0 ? gap : 0));
        }
    }

    private int renderLines(GuiGraphics g, List<DLine> lines, int x, int y, int right, int limitY) {
        boolean cut = false;
        for (int i = 0; i < lines.size(); i++) {
            DLine line = lines.get(i);
            y += line.gap;
            if (y + 9 > limitY) {
                cut = true;
                break;
            }
            if (line.bullet != 0) fillCircle(g, x + 3, y + 4, 2, line.bullet);
            int tx = x + (line.bullet != 0 ? 10 : 0);
            g.drawString(font, trimToWidth(line.text, right - tx), tx, y, line.color, false);
            y += 10;
        }
        if (cut && y + 9 <= limitY + 2) {
            g.drawString(font, "…", x, y, C_DIM, false);
        }
        return y;
    }

    // ===========================================================================================
    // Low-level drawing helpers
    // ===========================================================================================

    private static final int SHAPE_AA = 2;
    private static final ResourceLocation NODE_TEX_LOCKED =
            ResourceLocation.tryParse("talentatlas:textures/gui/node_locked.png");
    private static final ResourceLocation NODE_TEX_AVAILABLE =
            ResourceLocation.tryParse("talentatlas:textures/gui/node_available.png");
    private static final ResourceLocation NODE_TEX_LEARNABLE =
            ResourceLocation.tryParse("talentatlas:textures/gui/node_learnable.png");
    private static final ResourceLocation NODE_TEX_OWNED =
            ResourceLocation.tryParse("talentatlas:textures/gui/node_owned.png");

    private static void fillRoundedRect(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        if (r == 0 || (color >>> 24) == 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        for (int i = 0; i < h; i++) {
            int inset;
            if (i < r) {
                double dy = r - i - 0.5;
                inset = (int) Math.round(r - Math.sqrt(Math.max(0, r * r - dy * dy)));
            } else if (i >= h - r) {
                double dy = i - (h - r) + 0.5;
                inset = (int) Math.round(r - Math.sqrt(Math.max(0, r * r - dy * dy)));
            } else {
                inset = 0;
            }
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
        }
    }

    private static void box(GuiGraphics g, int x, int y, int w, int h, int r, int fill, int border) {
        if (w <= 0 || h <= 0) return;
        if ((border >>> 24) != 0) {
            fillRoundedRect(g, x, y, w, h, r, border);
            fillRoundedRect(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, r - 1), fill);
        } else {
            fillRoundedRect(g, x, y, w, h, r, fill);
        }
    }

    private static void fillCircle(GuiGraphics g, int cx, int cy, int r, int color) {
        if (r <= 0 || (color >>> 24) == 0) return;
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.floor(Math.sqrt((double) r * r - (double) dy * dy));
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    private static String normalizeShape(String shape) {
        return shape != null && TalentNode.SHAPES.contains(shape) ? shape : "circle";
    }

    private String shapeLabel(String shape) {
        return switch (normalizeShape(shape)) {
            case "diamond" -> tr("菱形");
            case "hexagon" -> tr("六边形");
            case "star" -> tr("星形");
            case "shield" -> tr("盾形");
            default -> tr("圆形");
        };
    }

    private static float iconSizeForShape(String shape) {
        return switch (normalizeShape(shape)) {
            case "diamond" -> 20f;
            case "hexagon" -> 22f;
            case "star" -> 18f;
            case "shield" -> 21f;
            default -> 23.5f;
        };
    }

    private static final float[][] SHAPE_CIRCLE = circlePoints(48);
    private static final float[][] SHAPE_HEXAGON = hexagonPoints();
    private static final float[][] SHAPE_STAR = starPoints();
    private static final float[][] SHAPE_DIAMOND = {
            {0f, -1f}, {0.82f, 0f}, {0f, 1f}, {-0.82f, 0f}
    };
    private static final float[][] SHAPE_SHIELD = {
            {-0.86f, -0.92f}, {0.86f, -0.92f}, {1.00f, -0.35f}, {0.92f, 0.22f},
            {0.58f, 0.68f}, {0f, 1.02f}, {-0.58f, 0.68f}, {-0.92f, 0.22f}, {-1.00f, -0.35f}
    };
    private static final float[] SCAN_X = new float[48];

    private static float[][] circlePoints(int n) {
        float[][] p = new float[n][];
        for (int i = 0; i < n; i++) {
            double a = -Math.PI / 2.0 + i * 2.0 * Math.PI / n;
            p[i] = new float[]{(float) Math.cos(a), (float) Math.sin(a)};
        }
        return p;
    }

    private static float[][] hexagonPoints() {
        float[][] p = new float[6][];
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3.0;
            p[i] = new float[]{(float) Math.cos(a), (float) Math.sin(a)};
        }
        return p;
    }

    private static float[][] starPoints() {
        float[][] p = new float[10][];
        for (int i = 0; i < 10; i++) {
            double a = -Math.PI / 2.0 + i * Math.PI / 5.0;
            float rr = (i & 1) == 0 ? 1f : 0.56f;
            p[i] = new float[]{(float) Math.cos(a) * rr, (float) Math.sin(a) * rr};
        }
        return p;
    }

    private static float[][] unitShape(String shape) {
        return switch (normalizeShape(shape)) {
            case "diamond" -> SHAPE_DIAMOND;
            case "hexagon" -> SHAPE_HEXAGON;
            case "star" -> SHAPE_STAR;
            case "shield" -> SHAPE_SHIELD;
            default -> SHAPE_CIRCLE;
        };
    }

    /**
     * Draws a cached unit polygon as a GPU triangle fan (baked into quads because the GUI
     * render type uses QUADS). This avoids hundreds of per-row fill calls per shape.
     */
    private void fillShape(GuiGraphics g, String shape, float cx, float cy, float radius, int color) {
        if (radius <= 0 || (color >>> 24) == 0) return;
        float[][] poly = unitShape(shape);
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0f);
        Matrix4f matrix = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        float a = ((color >>> 24) & 0xFF) / 255f;
        float r = ((color >> 16) & 0xFF) / 255f;
        float gr = ((color >> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        for (int i = 0; i < poly.length; i++) {
            float[] p1 = poly[i];
            float[] p2 = poly[(i + 1) % poly.length];
            float x1 = p1[0] * radius, y1 = p1[1] * radius;
            float x2 = p2[0] * radius, y2 = p2[1] * radius;
            vc.vertex(matrix, 0f, 0f, 0f).color(r, gr, b, a).endVertex();
            vc.vertex(matrix, x1, y1, 0f).color(r, gr, b, a).endVertex();
            vc.vertex(matrix, x2, y2, 0f).color(r, gr, b, a).endVertex();
            vc.vertex(matrix, x2, y2, 0f).color(r, gr, b, a).endVertex();
        }
        g.pose().popPose();
    }

    private static void drawGem(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = r - Math.abs(dy);
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    private static int lighten(int color, int add) {
        int a = (color >>> 24) & 0xFF;
        int r = Math.min(255, ((color >> 16) & 0xFF) + add);
        int gr = Math.min(255, ((color >> 8) & 0xFF) + add);
        int b = Math.min(255, (color & 0xFF) + add);
        return (a << 24) | (r << 16) | (gr << 8) | b;
    }

    private static ItemStack iconStack(String icon) {
        String key = icon == null ? "" : icon;
        ItemStack cached = ICON_CACHE.get(key);
        if (cached != null) return cached;
        ItemStack stack = ItemStack.EMPTY;
        try {
            ResourceLocation rl = ResourceLocation.tryParse(key);
            if (rl != null) {
                Item item = ForgeRegistries.ITEMS.getValue(rl);
                if (item != null && item != Items.AIR) stack = new ItemStack(item);
            }
        } catch (Throwable ignored) {
        }
        ICON_CACHE.put(key, stack);
        return stack;
    }

    private void drawItemIcon(GuiGraphics g, String icon, float cx, float cy, float size) {
        ItemStack stack = iconStack(icon);
        if (stack.isEmpty()) {
            fillCircle(g, Math.round(cx), Math.round(cy), Math.max(2, Math.round(size * 0.22f)), withAlpha(C_ACCENT, 0x66));
            return;
        }
        g.pose().pushPose();
        g.pose().translate(cx - size / 2f, cy - size / 2f, 0f);
        float s = size / 16f;
        g.pose().scale(s, s, 1f);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    private List<String> wrapLines(String text, int maxWidth) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        for (String para : text.split("\\r?\\n", -1)) {
            if (para.isEmpty()) {
                out.add("");
                continue;
            }
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < para.length(); ) {
                int cp = para.codePointAt(i);
                String ch = new String(Character.toChars(cp));
                i += Character.charCount(cp);
                if (line.length() > 0 && font.width(line.toString() + ch) > maxWidth) {
                    // Prefer the last space for Latin text (word wrap); CJK has no spaces and
                    // simply breaks between characters.
                    String current = line.toString();
                    int cut = current.lastIndexOf(' ');
                    if (cut > 0) {
                        out.add(current.substring(0, cut));
                        line = new StringBuilder(current.substring(cut + 1));
                    } else {
                        out.add(current);
                        line.setLength(0);
                    }
                }
                line.append(ch);
            }
            if (line.length() > 0 || out.isEmpty()) out.add(line.toString());
        }
        return out;
    }

    private String trimToWidth(String text, int maxWidth) {
        if (text == null) return "";
        if (font.width(text) <= maxWidth) return text;
        String ellipsis = "…";
        int end = text.length();
        while (end > 0 && font.width(text.substring(0, end) + ellipsis) > maxWidth) end--;
        return text.substring(0, Math.max(0, end)) + ellipsis;
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }

    private static int clampInt(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }

    private static final class Hit {
        final float x;
        final float y;
        final float w;
        final float h;

        Hit(float x, float y, float w, float h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    private static final class PickEntry {
        final String id;
        final String name;
        final boolean related;

        PickEntry(String id, String name, boolean related) {
            this.id = id;
            this.name = name;
            this.related = related;
        }
    }
}
