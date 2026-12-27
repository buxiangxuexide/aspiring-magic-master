package com.irontalents.client;

import com.irontalents.data.Requirement;
import com.irontalents.data.TalentDataset;
import com.irontalents.data.TalentEffect;
import com.irontalents.data.TalentFormatException;
import com.irontalents.data.TalentJson;
import com.irontalents.data.TalentNode;
import com.irontalents.data.TalentTree;
import com.irontalents.data.TalentValidator;
import com.irontalents.network.ModNetwork;
import static com.irontalents.i18n.L10n.tr;
import com.mojang.blaze3d.platform.InputConstants;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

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

    private static final int SIDEBAR_X = 16;
    private static final int SIDEBAR_Y = 64;
    private static final int SIDEBAR_W = 168;
    private static final int PANEL_H = 464;

    private static final int VIEW_Y = 64;
    private static final int VIEW_H = 464;

    private static final int DETAIL_X = 680;
    private static final int DETAIL_Y = 64;
    private static final int DETAIL_W = 264;
    private static final int DETAIL_H = 464;

    private static final int SIDEBAR_LIST_TOP = 102;
    private static final int SIDEBAR_ROW_H = 36;
    private static final int SIDEBAR_VISIBLE = 10;
    private static final int LEARN_BUTTON_Y = 486;

    // ---- palette ------------------------------------------------------------------------------
    private static final int C_BG_TOP = 0xFF06050D;
    private static final int C_BG_BOTTOM = 0xFF0F0B1B;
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

    private boolean panning = false;
    private float panLastX;
    private float panLastY;

    private boolean draggingNode = false;
    private String dragNodeId = null;
    private int dragStartNodeX;
    private int dragStartNodeY;
    private float dragMouseStartX;
    private float dragMouseStartY;

    private boolean linkMode = false;
    private String linkSourceId = null;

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
    /** When non-null, only hit targets inside [top, bottom] are registered while drawing. */
    private int[] hitClip = null;

    // ---- modal / picker state ----------------------------------------------------------------
    private String pickerMode = null; // "icon", "attribute" or "spell"
    private String pickerIconTarget = null; // "node.icon" or "tree.icon"
    private int pickerEffectIndex = -1;
    private List<PickEntry> pickerAll = new ArrayList<>();
    private List<PickEntry> pickerFiltered = new ArrayList<>();
    private List<PickEntry> pickerInventory = new ArrayList<>();
    private String pickerQuery = "";
    private String pickerFilterCache = null;
    private int pickerPage = 0;
    private boolean effectChooserOpen = false;
    private boolean jsonEditorOpen = false;
    private String jsonError = null;
    private int jsonScroll = 0;
    private int lastJsonCursor = -1;
    private int jsonTextX, jsonTextY, jsonTextW, jsonTextH;

    private String notice = null;
    private int noticeColor = C_TEXT;
    private long noticeUntil = 0L;

    private final LinkedHashMap<String, Hit> hits = new LinkedHashMap<>();
    private final List<Star> stars = new ArrayList<>();

    public TalentScreen(boolean startEditing) {
        super(Component.literal("憧憬成为魔法大师"));
        this.startEditing = startEditing;
        Random random = new Random(0x1A7E4C0DEL);
        for (int i = 0; i < 84; i++) {
            stars.add(new Star(random.nextFloat() * VW, random.nextFloat() * VH,
                    1 + random.nextInt(2), random.nextFloat() * 6.2831853f, 0.18f + random.nextFloat() * 0.32f));
        }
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
        sidebarScroll = 0;
        if (dataset.trees.isEmpty()) {
            addNewTree(false);
            setNotice(tr("已创建空白天赋页。请填写页名称，然后点「+ 新天赋」开始创作；完成后点「保存」。"), C_ACCENT, 6500);
        } else {
            ensureSelection(false);
            nodeId = null;
            fitView();
            setNotice(tr("作者编辑模式：点选或拖动节点，「+ 新天赋」添加内容，「保存」写入 config/irontalents/talents.json"), C_ACCENT, 6000);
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
        deleteArmedFor = null;
        resetArmed = false;
        dataset = TalentJson.copy(TalentClientState.dataset);
        ensureSelection(false);
        fitView();
        setNotice(hadUnsaved ? tr("已退出作者编辑，未保存的修改已丢弃") : tr("已退出作者编辑"), C_MUTED, 3200);
    }

    private void addNewTree(boolean announce) {
        int n = 1;
        while (dataset.findTree("tree_" + n) != null) n++;
        TalentTree tree = new TalentTree();
        tree.id = "tree_" + n;
        tree.name = tr("新天赋页");
        tree.icon = "minecraft:enchanted_book";
        tree.description = "";
        dataset.trees.add(tree);
        treeId = tree.id;
        nodeId = null;
        dirty = true;
        linkMode = false;
        linkSourceId = null;
        deleteArmedFor = null;
        panX = 0f;
        panY = 0f;
        zoom = 1f;
        sidebarScroll = Math.max(0, dataset.trees.size() - SIDEBAR_VISIBLE);
        if (announce) setNotice(tr("已新建空白天赋页。请填写页名称，或点「+ 新天赋」添加节点。"), C_ACCENT, 4200);
    }

    private void fitView() {
        TalentTree tree = curTree();
        if (tree == null || tree.talents.isEmpty()) {
            panX = 0f;
            panY = 0f;
            zoom = 1f;
            return;
        }
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (TalentNode node : tree.talents) {
            minX = Math.min(minX, node.x);
            maxX = Math.max(maxX, node.x);
            minY = Math.min(minY, node.y);
            maxY = Math.max(maxY, node.y);
        }
        float contentW = Math.max(1, (maxX - minX)) * GRID + NODE_R * 3.4f;
        float contentH = Math.max(1, (maxY - minY)) * GRID + NODE_R * 3.4f;
        float availW = viewW() - 64f;
        float availH = VIEW_H - 106f;
        zoom = clamp(Math.min(availW / contentW, availH / contentH), 0.35f, 1.15f);
        panX = -((minX + maxX) / 2f) * GRID * zoom;
        panY = -((minY + maxY) / 2f) * GRID * zoom - 6f;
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

    /** The viewport grows into the space of collapsed floating side panels. */
    private int viewX() {
        return pagesOpen ? 192 : 16;
    }

    private int viewW() {
        int right = detailOpen ? DETAIL_X - 8 : 944;
        return right - viewX();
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
                int nx = dragStartNodeX + Math.round((mx - dragMouseStartX) / (GRID * zoom));
                int ny = dragStartNodeY + Math.round((my - dragMouseStartY) / (GRID * zoom));
                if (nx != node.x || ny != node.y) {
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
        if (effectChooserOpen) return true;
        if (focused != null) finishEdit();
        if (detailOpen && editMode && curNode() != null
                && in(mx, my, DETAIL_X, DETAIL_Y, DETAIL_W, DETAIL_H)) {
            detailScroll = clampInt(detailScroll + (delta > 0 ? -32 : 32), 0, Math.max(0, detailMaxScroll));
            return true;
        }
        if (pagesOpen && in(mx, my, SIDEBAR_X, SIDEBAR_Y, SIDEBAR_W, PANEL_H)) {
            int maxScroll = Math.max(0, dataset.trees.size() - SIDEBAR_VISIBLE);
            if (maxScroll > 0) {
                sidebarScroll = clampInt(sidebarScroll - (int) Math.signum(delta), 0, maxScroll);
                return true;
            }
            return false;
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
        if (pickerMode != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) closePicker();
            return true;
        }
        if (effectChooserOpen) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) effectChooserOpen = false;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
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
        return key.startsWith("tree.") || key.startsWith("node.");
    }

    private String getFieldValue(String key) {
        if (key.equals(PICKER_SEARCH_FIELD)) return pickerQuery;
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
                case "node.cost" -> Integer.toString(node.cost);
                case "node.maxRank" -> Integer.toString(node.maxRank);
                case "node.x" -> Integer.toString(node.x);
                case "node.y" -> Integer.toString(node.y);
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
            detailScroll = 0;
            fitView();
            return;
        }
        if (id.equals("toggle_detail")) {
            detailOpen = !detailOpen;
            fitView();
            return;
        }
        if (id.equals("modal_bg")) {
            if (pickerMode != null) closePicker();
            else if (effectChooserOpen) effectChooserOpen = false;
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
        if (id.startsWith("pick_spell:")) {
            int index;
            try {
                index = Integer.parseInt(id.substring("pick_spell:".length()));
            } catch (NumberFormatException e) {
                return;
            }
            openSpellPicker(index);
            return;
        }
        if (id.equals("edit_effects_json")) {
            openJsonEditor();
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
            if (TalentClientState.spent > 0 || TalentClientState.totalRanks() > 0) {
                if (wasResetArmed) {
                    resetArmed = false;
                    ModNetwork.sendToServer(new ModNetwork.ResetPayload());
                    setNotice(tr("正在重置全部天赋…"), C_ACCENT, 2500);
                } else {
                    resetArmed = true;
                    setNotice(tr("再次点击「确认重置」：清空全部已学天赋并返还 %s 点", TalentClientState.spent), C_GOLD, 5000);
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
                deleteArmedFor = null;
                fitView();
            }
            return;
        }
        if (id.startsWith("node:")) {
            handleNodeClick(id.substring("node:".length()), mx, my);
            return;
        }
        if (id.equals("new_node") || id.equals("new_node_panel")) {
            if (editMode) addNewNode();
            return;
        }
        if (id.equals("link")) {
            if (editMode) {
                linkMode = !linkMode;
                linkSourceId = linkMode ? nodeId : null;
                if (linkMode) {
                    if (linkSourceId != null) {
                        setNotice(tr("连接模式：请依次点击「%s」的前置节点，可多选；再次点击源节点结束。", nodeName(linkSourceId)), C_CYAN, 5000);
                    } else {
                        setNotice(tr("连接模式：先点击一个节点作为「子天赋」。"), C_CYAN, 4000);
                    }
                }
            }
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
        return node == null ? id : (node.name == null || node.name.isBlank() ? node.id : node.name);
    }

    private void handleNodeClick(String rest, float mx, float my) {
        int sep = rest.indexOf(':');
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
                setNotice(tr("已选择子天赋「%s」。请点击它的前置节点；再点一次源节点或「完成连接」结束。", nodeName(node.id)), C_CYAN, 5000);
                return;
            }
            if (linkSourceId.equals(node.id)) {
                linkSourceId = null;
                setNotice(tr("已结束连接模式的选择（工具仍保持开启，可点击下一个子天赋）。"), C_MUTED, 3000);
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

    private void addNewNode() {
        TalentTree tree = curTree();
        if (tree == null) return;
        if (!editMode) return;
        int baseX = Math.round(-panX / (GRID * zoom));
        int baseY = Math.round(-panY / (GRID * zoom));
        Set<String> occupied = new HashSet<>();
        for (TalentNode n : tree.talents) occupied.add(n.x + "," + n.y);
        int bx = baseX, by = baseY;
        boolean found = false;
        for (int radius = 0; radius <= 12 && !found; radius++) {
            for (int dx = -radius; dx <= radius && !found; dx++) {
                for (int dy = -radius; dy <= radius && !found; dy++) {
                    if (Math.max(Math.abs(dx), Math.abs(dy)) != radius) continue;
                    int tx = baseX + dx, ty = baseY + dy;
                    if (!occupied.contains(tx + "," + ty)) {
                        bx = tx;
                        by = ty;
                        found = true;
                    }
                }
            }
        }
        int n = 1;
        while (tree.findNode("talent_" + n) != null) n++;
        TalentNode node = new TalentNode();
        node.id = "talent_" + n;
        node.name = tr("新天赋");
        node.icon = "minecraft:enchanted_book";
        node.x = bx;
        node.y = by;
        node.cost = 1;
        node.maxRank = 1;
        tree.talents.add(node);
        nodeId = node.id;
        deleteArmedFor = null;
        linkMode = false;
        linkSourceId = null;
        dirty = true;
        setNotice(tr("已新建天赋「%s」：请在右侧填写名称、图标、消耗与效果，然后保存。", node.id), C_ACCENT, 4200);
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
        }
        nodeId = null;
        deleteArmedFor = null;
        linkMode = false;
        linkSourceId = null;
        dirty = true;
        setNotice(tr("已从编辑稿中删除「%s」及其相关前置引用（保存后生效）", removedName), C_GOLD, 4000);
    }

    private void addEffectTemplate(String kind) {
        TalentNode node = curNode();
        if (node == null || !editMode) return;
        TalentEffect template;
        try {
            template = switch (kind) {
                case "attr" -> TalentJson.parseEffects("[{\"type\":\"attribute\",\"attribute\":\"irons_spellbooks:max_mana\",\"amount\":10,\"per_rank\":0,\"operation\":\"add\"}]").get(0);
                case "spell" -> TalentJson.parseEffects("[{\"type\":\"spell\",\"spell\":\"irons_spellbooks:eldritch_blast\"}]").get(0);
                case "tag" -> TalentJson.parseEffects("[{\"type\":\"tag\",\"tag\":\"irontalents:example\"}]").get(0);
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
        setNotice(tr("正在保存到 config/irontalents/talents.json …"), C_ACCENT, 8000);
    }

    // ===========================================================================================
    // Rendering — entry + helpers
    // ===========================================================================================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        g.fillGradient(0, 0, this.width, this.height, C_BG_TOP, C_BG_BOTTOM);
        float mx = vx(mouseX);
        float my = vy(mouseY);

        g.pose().pushPose();
        g.pose().translate(uiOffX, uiOffY, 0);
        g.pose().scale(uiScale, uiScale, 1f);

        drawBackdrop(g);
        if (anyModalOpen()) {
            // Modal content is the only clickable thing while it is visible.
            hits.clear();
            drawModal(g, mx, my);
        } else {
            drawHeader(g, mx, my);
            drawViewport(g, mx, my);
            if (pagesOpen) drawSidebar(g, mx, my);
            if (detailOpen) drawDetailPanel(g, mx, my);
            drawNotice(g);
        }

        g.pose().popPose();
    }

    private void drawBackdrop(GuiGraphics g) {
        fillCircle(g, 110, 30, 280, 0x14A879FF);
        fillCircle(g, 850, 520, 300, 0x122E8ACE);
        fillCircle(g, 480, 300, 260, 0x0A8B6CFF);
        long now = System.currentTimeMillis();
        for (Star star : stars) {
            double twinkle = 0.55 + 0.45 * Math.sin(now * 0.0012 + star.phase);
            int alpha = (int) (255 * star.alpha * twinkle);
            if (alpha <= 2) continue;
            int color = (alpha << 24) | 0xD8CCFF;
            int s = star.size;
            g.fill((int) star.x, (int) star.y, (int) star.x + s, (int) star.y + s, color);
        }
    }

    private void drawHeader(GuiGraphics g, float mx, float my) {
        actionButton(g, mx, my, "toggle_pages", 16, 14, 92, 28,
                tr("天赋页") + (pagesOpen ? "  ▾" : "  ▸"),
                pagesOpen ? STYLE_CYAN_ACTIVE : STYLE_GHOST, true);
        actionButton(g, mx, my, "toggle_detail", 512, 14, 112, 28,
                (editMode ? tr("作者编辑") : tr("天赋详情")) + (detailOpen ? "  ▾" : "  ▸"),
                detailOpen ? STYLE_CYAN_ACTIVE : STYLE_GHOST, true);
        if (TalentClientState.spent > 0 || TalentClientState.totalRanks() > 0) {
            actionButton(g, mx, my, "reset", 632, 15, 72, 26,
                    resetArmed ? tr("确认重置") : tr("重置天赋"),
                    resetArmed ? STYLE_DANGER : STYLE_GHOST, true);
        }
        drawPointsChip(g, 712, 12, 198, 32);
        actionButton(g, mx, my, "close", 918, 14, 26, 28, "×", STYLE_GHOST, true);
    }

    private void drawPointsChip(GuiGraphics g, int x, int y, int w, int h) {
        int border = TalentClientState.points > 0 ? 0xFF6F562D : C_PANEL_BORDER;
        box(g, x, y, w, h, 8, 0xF2141024, border);
        drawGem(g, x + 15, y + h / 2, 6, TalentClientState.points > 0 ? C_GOLD : C_DIM);
        g.drawString(font, tr("可用天赋点"), x + 29, y + 11, C_MUTED, false);
        String value = Integer.toString(TalentClientState.points);
        g.drawString(font, value, x + w - 12 - font.width(value), y + 11,
                TalentClientState.points > 0 ? C_GOLD : C_TEXT, true);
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
        return pickerMode != null || effectChooserOpen || jsonEditorOpen;
    }

    private void drawModal(GuiGraphics g, float mx, float my) {
        hits.put("modal_bg", new Hit(0, 0, VW, VH));
        g.fill(0, 0, VW, VH, 0xB3000000);
        if (pickerMode != null) drawPickerModal(g, mx, my);
        else if (jsonEditorOpen) drawJsonEditor(g, mx, my);
        else if (effectChooserOpen) drawEffectChooser(g, mx, my);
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
        } else if ("attribute".equals(pickerMode)) {
            title = tr("选择属性");
            subtitle = tr("整合包中的全部属性 · 铁魔法及附属优先，可搜索名称或 ID");
        } else {
            title = tr("选择法术");
            subtitle = tr("当前启用的全部法术 · 可搜索名称或 ID");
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

    private void drawEffectChooser(GuiGraphics g, float mx, float my) {
        int w = 460, h = 182;
        int x = (VW - w) / 2, y = (VH - h) / 2;
        box(g, x, y, w, h, 10, 0xFF14101F, 0xFF5D4B95);
        g.drawCenteredString(font, tr("添加效果"), x + w / 2, y + 11, C_GOLD);
        g.drawCenteredString(font, tr("选择要添加的效果类型："), x + w / 2, y + 26, C_DIM);
        actionButton(g, mx, my, "chooserclose", x + w - 28, y + 6, 20, 18, "×", STYLE_GHOST, true);
        int bw = (w - 28 - 18) / 4;
        int by = y + 48;
        actionButton(g, mx, my, "fxadd:attr", x + 14, by, bw, 72, tr("属性"), STYLE_PRIMARY, true);
        actionButton(g, mx, my, "fxadd:spell", x + 14 + (bw + 6), by, bw, 72, tr("法术"), STYLE_PRIMARY, true);
        actionButton(g, mx, my, "fxadd:tag", x + 14 + (bw + 6) * 2, by, bw, 72, tr("标签"), STYLE_GHOST, true);
        actionButton(g, mx, my, "fxadd:cmd", x + 14 + (bw + 6) * 3, by, bw, 72, tr("指令"), STYLE_GHOST, true);
        g.drawCenteredString(font, tr("属性效果可多条叠加；添加后可以删除。"), x + w / 2, y + h - 28, C_DIM);
    }

    private void drawJsonEditor(GuiGraphics g, float mx, float my) {
        int x = 130, y = 24, w = 700, h = 492;
        box(g, x, y, w, h, 10, 0xFF14101F, 0xFF5D4B95);
        g.drawString(font, tr("效果 JSON（高级）"), x + 16, y + 10, C_GOLD, true);
        g.drawString(font, trimToWidth(tr("给熟悉 JSON 的作者：直接编辑此节点的效果数组。Enter 换行，Ctrl+Enter 应用。"), w - 32),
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
        jsonError = null;
        jsonScroll = 0;
        lastJsonCursor = -1;
        if (focused != null && JSON_EDITOR_FIELD.equals(focused)) clearEditFocus();
    }

    private void applyJsonEditor() {
        if (!jsonEditorOpen) return;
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
        return "attribute".equals(pickerMode) ? effect.str("attribute", "") : effect.str("spell", "");
    }

    private void openPickerCommon(String mode) {
        if (!editMode) return;
        clearEditFocus();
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

    private void openSpellPicker(int effectIndex) {
        openPickerCommon("spell");
        pickerIconTarget = null;
        pickerEffectIndex = effectIndex;
        pickerAll = buildSpellEntries();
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
            if ("attribute".equals(mode)) effect.raw.addProperty("attribute", e.id);
            else effect.raw.addProperty("spell", e.id);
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
                out.add(new PickEntry(id, name, isIronRelatedAttribute(id, name)));
            }
        } catch (Throwable ignored) {
        }
        out.sort((a, b) -> {
            if (a.related != b.related) return a.related ? -1 : 1;
            int c = a.name.compareToIgnoreCase(b.name);
            return c != 0 ? c : a.id.compareTo(b.id);
        });
        return out;
    }

    private static boolean isIronRelatedAttribute(String id, String name) {
        if (id.startsWith("irons_spellbooks:")) return true;
        String s = (id + " " + name).toLowerCase(Locale.ROOT);
        return s.contains("spell") || s.contains("mana") || s.contains("cast") || s.contains("cooldown")
                || s.contains("magic") || name.contains("法术") || name.contains("法力") || name.contains("魔力")
                || name.contains("吟唱") || name.contains("冷却");
    }

    private List<PickEntry> buildSpellEntries() {
        LinkedHashMap<String, PickEntry> map = new LinkedHashMap<>();
        try {
            for (AbstractSpell spell : SpellRegistry.getEnabledSpells()) {
                if (spell == null || spell == SpellRegistry.none()) continue;
                ResourceLocation rl = spell.getSpellResource();
                if (rl != null) {
                    String id = rl.toString();
                    if (!map.containsKey(id)) map.put(id, new PickEntry(id, spellName(id), true));
                }
            }
        } catch (Throwable ignored) {
        }
        List<PickEntry> out = new ArrayList<>(map.values());
        out.sort((a, b) -> {
            int c = a.name.compareToIgnoreCase(b.name);
            return c != 0 ? c : a.id.compareTo(b.id);
        });
        return out;
    }

    // ===========================================================================================
    // Rendering — sidebar
    // ===========================================================================================

    private void drawSidebar(GuiGraphics g, float mx, float my) {
        box(g, SIDEBAR_X, SIDEBAR_Y, SIDEBAR_W, PANEL_H, 10, C_PANEL, C_PANEL_BORDER);
        g.drawString(font, tr("天赋页"), SIDEBAR_X + 12, SIDEBAR_Y + 11, C_GOLD, true);
        String pageCount = tr("%s 页", dataset.trees.size());
        g.drawString(font, pageCount, SIDEBAR_X + SIDEBAR_W - 12 - font.width(pageCount), SIDEBAR_Y + 11, C_DIM, false);
        g.fill(SIDEBAR_X + 12, SIDEBAR_Y + 26, SIDEBAR_X + SIDEBAR_W - 12, SIDEBAR_Y + 27, 0xAA2E2745);

        int maxScroll = Math.max(0, dataset.trees.size() - SIDEBAR_VISIBLE);
        sidebarScroll = clampInt(sidebarScroll, 0, maxScroll);

        if (dataset.trees.isEmpty()) {
            g.drawString(font, tr("暂无天赋页"), SIDEBAR_X + 14, SIDEBAR_LIST_TOP + 6, C_DIM, false);
        }

        int rowW = SIDEBAR_W - 20;
        int rowX = SIDEBAR_X + 10;
        for (int i = 0; i < dataset.trees.size(); i++) {
            if (i < sidebarScroll || i >= sidebarScroll + SIDEBAR_VISIBLE) continue;
            TalentTree tree = dataset.trees.get(i);
            int ry = SIDEBAR_LIST_TOP + (i - sidebarScroll) * SIDEBAR_ROW_H;
            boolean selected = tree.id.equals(treeId);
            boolean hover = in(mx, my, rowX, ry, rowW, 32);
            if (selected) {
                box(g, rowX, ry, rowW, 32, 6, 0xFF2A2250, C_ACCENT);
                g.fill(rowX + 2, ry + 7, rowX + 4, ry + 25, C_GOLD);
            } else {
                box(g, rowX, ry, rowW, 32, 6, hover ? 0xCC1D182F : 0x6614101F, hover ? 0xFF5A4B83 : 0x00000000);
            }
            drawItemIcon(g, tree.icon, rowX + 18, ry + 16, 16);
            String label = trimToWidth(tree.name == null || tree.name.isBlank() ? tree.id : tree.name, rowW - 38);
            g.drawString(font, label, rowX + 32, ry + 4, selected ? C_TEXT : 0xFFD8D0EC, false);
            int owned = ownedCount(tree);
            String prog = tr("%s / %s 已学", owned, tree.talents.size());
            g.drawString(font, prog, rowX + 32, ry + 17, selected ? C_GOLD : C_DIM, false);
            hits.put("tree:" + tree.id, new Hit(rowX, ry, rowW, 32));
        }

        if (maxScroll > 0) {
            int trackTop = SIDEBAR_LIST_TOP;
            int trackH = SIDEBAR_VISIBLE * SIDEBAR_ROW_H - 4;
            int thumbH = Math.max(18, trackH * SIDEBAR_VISIBLE / dataset.trees.size());
            int thumbY = trackTop + (trackH - thumbH) * sidebarScroll / maxScroll;
            g.fill(SIDEBAR_X + SIDEBAR_W - 8, trackTop, SIDEBAR_X + SIDEBAR_W - 5, trackTop + trackH, 0x66241E38);
            g.fill(SIDEBAR_X + SIDEBAR_W - 8, thumbY, SIDEBAR_X + SIDEBAR_W - 5, thumbY + thumbH, C_ACCENT_DEEP);
        }

        int fy = SIDEBAR_Y + PANEL_H - 34;
        if (editMode) {
            actionButton(g, mx, my, "new_tree", rowX, fy, rowW, 24, tr("+ 新建天赋页"), STYLE_GHOST, true);
        } else if (TalentClientState.canEdit) {
            actionButton(g, mx, my, "enter_edit_side", rowX, fy, rowW, 24, tr("作者编辑"), STYLE_GHOST, true);
        } else {
            String hint = tr("K 打开 / 关闭");
            g.drawString(font, hint, SIDEBAR_X + (SIDEBAR_W - font.width(hint)) / 2, fy + 7, C_DIM, false);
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
        box(g, viewX(), VIEW_Y, viewW(), VIEW_H, 10, 0xE20B0916, C_PANEL_BORDER);
        for (int gx = viewX() + 22; gx < viewX() + viewW() - 8; gx += 28) {
            for (int gy = VIEW_Y + 22; gy < VIEW_Y + VIEW_H - 8; gy += 28) {
                g.fill(gx, gy, gx + 1, gy + 1, 0x14B79BFF);
            }
        }

        TalentTree tree = curTree();
        if (tree == null) {
            drawEmptyState(g, mx, my, false);
            drawZoomControls(g, mx, my);
            return;
        }
        if (tree.talents.isEmpty()) {
            drawEmptyState(g, mx, my, true);
            if (editMode) drawEditToolbar(g, mx, my);
            drawZoomControls(g, mx, my);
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
        if (editMode) drawEditToolbar(g, mx, my);
        else drawBottomHint(g);
        drawZoomControls(g, mx, my);
    }

    private void drawEmptyState(GuiGraphics g, float mx, float my, boolean hasTree) {
        int cx = viewX() + viewW() / 2;
        int cy = VIEW_Y + VIEW_H / 2 - 50;
        drawSigil(g, cx, cy);
        String title = hasTree ? tr("此页尚无天赋") : tr("尚未配置天赋");
        g.drawCenteredString(font, title, cx, cy + 58, C_TEXT);
        String line1 = hasTree ? tr("这个天赋页是空的。") : tr("整合包作者还没有添加任何天赋内容。");
        g.drawCenteredString(font, line1, cx, cy + 76, C_MUTED);
        String line2 = TalentClientState.canEdit
                ? (hasTree ? tr("在编辑模式中点击左下角「+ 新天赋」开始创建。") : tr("你可以进入作者编辑模式，用可视化的方式创建天赋树。"))
                : tr("请联系整合包作者，或按 K 随时回来看看。");
        g.drawCenteredString(font, trimToWidth(line2, viewW() - 60), cx, cy + 90, C_DIM);
        if (TalentClientState.canEdit && !editMode) {
            actionButton(g, mx, my, "enter_edit_main", cx - 84, cy + 110, 168, 28, tr("进入作者编辑模式"), STYLE_GOLD, true);
        }
        if (editMode) {
            String hint = hasTree ? tr("或点击右侧的「+ 添加第一个天赋」") : tr("先在右侧填写页名称，再开始添加天赋");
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
        drawItemIcon(g, "irons_spellbooks:arcane_essence", cx, cy, 40);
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

                float midY = (cy1 + cy2) / 2f;
                int steps = 22;
                float prevX = cx1, prevY = cy1;
                int thickness = selected ? 3 : 2;
                for (int i = 1; i <= steps; i++) {
                    float t = i / (float) steps;
                    float u = 1f - t;
                    float x = u * u * u * cx1 + 3 * u * u * t * cx1 + 3 * u * t * t * cx2 + t * t * t * cx2;
                    float y = u * u * u * cy1 + 3 * u * u * t * midY + 3 * u * t * t * midY + t * t * t * cy2;
                    drawThickSegment(g, prevX, prevY, x, y, thickness + 2, 0x6608060F);
                    drawThickSegment(g, prevX, prevY, x, y, thickness, color);
                    prevX = x;
                    prevY = y;
                }
            }
        }
    }

    private void drawThickSegment(GuiGraphics g, float x0, float y0, float x1, float y1, int thickness, int color) {
        int steps = (int) Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        if (steps <= 0) steps = 1;
        int half = thickness / 2;
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            int x = Math.round(x0 + (x1 - x0) * t);
            int y = Math.round(y0 + (y1 - y0) * t);
            g.fill(x - half, y - half, x - half + thickness, y - half + thickness, color);
        }
    }

    private float nodeX(TalentNode node) {
        return viewX() + viewW() / 2f + panX + node.x * (float) GRID * zoom;
    }

    private float nodeY(TalentNode node) {
        return VIEW_Y + VIEW_H / 2f + panY + node.y * (float) GRID * zoom;
    }

    private boolean prerequisitesMetState(TalentTree tree, TalentNode node) {
        for (Requirement req : node.requires) {
            TalentNode target = tree.findNode(req.id);
            if (target == null) return false;
            if (TalentClientState.rank(tree.id, target.id) < req.rank) return false;
        }
        return true;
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
        boolean canLearn = !maxed && prereq && TalentClientState.points >= node.cost;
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
        int body = owned ? 0xFF241B30 : 0xFF151126;

        boolean hovered = in(mx, my, cx - r - 5, cy - r - 5, (r + 5) * 2, (r + 5) * 2)
                && mx >= viewX() && mx <= viewX() + viewW() && my >= VIEW_Y && my <= VIEW_Y + VIEW_H;

        g.pose().pushPose();
        g.pose().translate(cx, cy, 0f);
        g.pose().scale(zoom, zoom, 1f);

        if (owned || canLearn || selected || linkSource) {
            fillCircle(g, 0, 0, NODE_R + 12, withAlpha(theme, 0x1C));
            fillCircle(g, 0, 0, NODE_R + 7, withAlpha(theme, 0x28));
        }
        if (selected) fillCircle(g, 0, 0, NODE_R + 5, 0xFFFFFFFF);
        else if (linkSource) fillCircle(g, 0, 0, NODE_R + 5, C_GOLD);
        else if (isPrereqOfSource) fillCircle(g, 0, 0, NODE_R + 4, C_CYAN);
        else if (hovered) fillCircle(g, 0, 0, NODE_R + 4, 0x88FFFFFF);

        fillCircle(g, 0, 0, NODE_R, theme);
        fillCircle(g, 0, 0, NODE_R - 2, body);

        ItemStack stack = iconStack(node.icon);
        if (!stack.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(-14f, -14f, 0f);
            g.pose().scale(1.75f, 1.75f, 1f);
            g.renderItem(stack, 0, 0);
            g.pose().popPose();
        } else {
            String q = "?";
            g.drawString(font, q, -font.width(q) / 2, -4, C_MUTED, false);
        }

        if (!prereq && !owned) fillCircle(g, 0, 0, NODE_R - 3, 0x9E0C0915);
        if (hovered) fillCircle(g, 0, 0, NODE_R - 2, 0x10FFFFFF);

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
            String label = trimToWidth(node.name == null || node.name.isBlank() ? node.id : node.name, 122);
            int tw = font.width(label);
            int ty = Math.round(cy + r + 6);
            g.drawString(font, label, Math.round(cx - tw / 2f), ty,
                    selected ? C_TEXT : (owned ? 0xFFEBD8B4 : (prereq ? 0xFFDCD3F1 : C_DIM)), true);
        }

        hits.put("node:" + tree.id + ":" + node.id,
                new Hit(cx - r - 5, cy - r - 5, (r + 5) * 2, (r + 5) * 2));
    }

    private void drawEditToolbar(GuiGraphics g, float mx, float my) {
        int y = 496;
        int h = 22;
        int x = viewX() + 12;
        actionButton(g, mx, my, "new_node", x, y, 80, h, tr("+ 新天赋"), STYLE_PRIMARY, true);
        x += 86;
        actionButton(g, mx, my, "link", x, y, 76, h, linkMode ? tr("完成连接") : tr("连接前置"),
                linkMode ? STYLE_CYAN_ACTIVE : STYLE_GHOST, true);
        x += 82;
        actionButton(g, mx, my, "save", x, y, 50, h, savePending ? tr("保存中") : tr("保存"), STYLE_GOLD, !savePending);
        x += 56;
        actionButton(g, mx, my, "discard", x, y, 50, h, tr("放弃"), STYLE_DANGER, true);
        x += 62;
        if (savePending) {
            g.drawString(font, tr("写入中…"), x, y + 7, C_ACCENT, false);
        } else if (dirty) {
            fillCircle(g, x + 3, y + 11, 3, C_RED);
            g.drawString(font, tr("未保存"), x + 10, y + 7, C_RED, false);
        } else {
            g.drawString(font, tr("已同步"), x, y + 7, C_DIM, false);
        }
    }

    private static final int STYLE_CYAN_ACTIVE = 5;

    private void drawBottomHint(GuiGraphics g) {
        g.drawString(font, tr("拖动空白处平移 · 滚轮缩放 · 点击节点查看详情"), viewX() + 12, 502, C_DIM, false);
    }

    private void drawZoomControls(GuiGraphics g, float mx, float my) {
        int y = 496;
        int zx = viewX() + viewW() - 94;
        actionButton(g, mx, my, "fit", zx, y, 42, 22, tr("居中"), STYLE_GHOST, true);
        actionButton(g, mx, my, "zoom_out", zx + 46, y, 22, 22, "-", STYLE_GHOST, true);
        actionButton(g, mx, my, "zoom_in", zx + 72, y, 22, 22, "+", STYLE_GHOST, true);
    }

    private void drawLinkBanner(GuiGraphics g) {
        String text;
        if (linkSourceId == null) {
            text = tr("连接模式：点击一个节点作为「子天赋」");
        } else {
            text = tr("连接模式：为「%s」点选前置（可多选）；再点源节点结束", trimToWidth(nodeName(linkSourceId), 90));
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

    private void drawDetailPanel(GuiGraphics g, float mx, float my) {
        box(g, DETAIL_X, DETAIL_Y, DETAIL_W, DETAIL_H, 10, C_PANEL, C_PANEL_BORDER);
        if (editMode) {
            drawEditorPanel(g, mx, my);
        } else {
            drawPlayerPanel(g, mx, my);
        }
    }

    private void drawPlayerPanel(GuiGraphics g, float mx, float my) {
        int x = DETAIL_X + 12;
        int w = DETAIL_W - 24;
        g.drawString(font, tr("天赋详情"), x, DETAIL_Y + 11, C_GOLD, true);
        g.fill(x, DETAIL_Y + 26, x + w, DETAIL_Y + 27, 0x662E2745);

        TalentTree tree = curTree();
        TalentNode node = curNode();
        if (tree == null || node == null) {
            drawOverview(g, x, w);
            return;
        }

        boolean needs = prerequisitesMetState(tree, node);
        int rank = TalentClientState.rank(tree.id, node.id);
        int maxRank = Math.max(1, node.maxRank);
        boolean maxed = rank >= maxRank;
        boolean affordable = TalentClientState.points >= node.cost;
        int theme = rank > 0 ? C_GOLD : (needs ? (affordable ? C_CYAN : C_ACCENT) : 0xFF625B7D);

        int frameX = x;
        int frameY = DETAIL_Y + 34;
        box(g, frameX, frameY, 46, 46, 8, 0xFF0E0B18, theme);
        drawItemIcon(g, node.icon, frameX + 23, frameY + 23, 28);

        int nameX = frameX + 56;
        int nameW = x + w - nameX;
        String name = node.name == null || node.name.isBlank() ? node.id : node.name;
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
            state = tr("未解锁 · 前置未满足");
            stateColor = 0xFFA99BC4;
        } else if (!affordable) {
            state = tr("可学习 · 天赋点不足");
            stateColor = C_ACCENT;
        } else {
            state = tr("可以学习");
            stateColor = C_CYAN;
        }
        g.drawString(font, state, nameX, ny + 1, stateColor, false);

        g.fill(x, DETAIL_Y + 86, x + w, DETAIL_Y + 87, 0x662E2745);

        List<DLine> lines = new ArrayList<>();
        int displayRank = rank > 0 ? rank : 1;
        String effectHeading = tr("效果描述");
        if (maxRank > 1) {
            effectHeading = rank > 0 ? tr("效果描述 · 当前 %s 级", rank) : tr("效果描述 · 首级效果");
        }
        lines.add(new DLine(effectHeading, C_ACCENT, 0, 6));
        if (node.effectDescription != null && !node.effectDescription.isBlank()) {
            addWrapped(lines, node.effectDescription, w, 0xFFE3DBF7, 0, 0);
        } else if (node.effects.isEmpty()) {
            lines.add(new DLine(tr("无效果（仅作节点 / 前置）"), C_DIM, 0, 0));
        } else {
            for (TalentEffect effect : node.effects) {
                for (String text : describeEffect(effect, displayRank)) {
                    lines.add(new DLine(trimToWidth(text, w - 10), 0xFFE3DBF7, C_GOLD, 0));
                }
            }
        }

        if (node.description != null && !node.description.isEmpty()) {
            lines.add(new DLine(tr("作者描述"), C_ACCENT, 0, 7));
            List<String> desc = new ArrayList<>();
            for (String para : node.description) desc.addAll(wrapLines(para, w));
            if (desc.size() > 5) {
                desc = new ArrayList<>(desc.subList(0, 5));
                desc.set(4, trimToWidth(desc.get(4) + "…", w));
            }
            for (String line : desc) lines.add(new DLine(line, 0xFFE3DBF7, 0, 0));
        }

        lines.add(new DLine(tr("前置条件"), C_ACCENT, 0, 7));
        if (node.requires.isEmpty()) {
            lines.add(new DLine(tr("无（起点天赋）"), C_DIM, 0, 0));
        } else {
            for (Requirement req : node.requires) {
                TalentNode target = tree.findNode(req.id);
                if (target == null) {
                    lines.add(new DLine(tr("缺失的前置：%s", req.id), C_RED, C_RED, 0));
                    continue;
                }
                int tr = TalentClientState.rank(tree.id, target.id);
                boolean ok = tr >= req.rank;
                String tname = target.name == null || target.name.isBlank() ? target.id : target.name;
                String suffix = req.rank > 1 ? tr(" · 需 %s 级", req.rank) : "";
                lines.add(new DLine(trimToWidth(tname + suffix + "  (" + tr + "/" + req.rank + ")", w - 10),
                        ok ? C_TEXT : 0xFFDAB6BE, ok ? C_GREEN : C_RED, 0));
            }
        }

        renderLines(g, lines, x, DETAIL_Y + 96, x + w, 482);

        int buttonY = LEARN_BUTTON_Y;
        if (maxed) {
            actionButton(g, mx, my, "learn", x, buttonY, w, 32,
                    maxRank > 1 ? tr("已满级 · %s/%s", rank, maxRank) : tr("已习得"), STYLE_GOLD, false);
        } else if (!needs) {
            actionButton(g, mx, my, "learn", x, buttonY, w, 32, tr("前置未满足"), STYLE_PRIMARY, false);
        } else if (!affordable) {
            actionButton(g, mx, my, "learn", x, buttonY, w, 32, tr("天赋点不足（需要 %s 点）", node.cost), STYLE_PRIMARY, false);
        } else {
            String cost = node.cost == 0 ? tr("免费") : tr("消耗 %s 点", node.cost);
            String label = rank > 0 ? tr("提升等级 · %s", cost) : tr("学习天赋 · %s", cost);
            actionButton(g, mx, my, "learn", x, buttonY, w, 32, label, STYLE_GOLD, true);
        }
    }

    private void drawOverview(GuiGraphics g, int x, int w) {
        TalentTree tree = curTree();
        int y = DETAIL_Y + 36;
        if (tree == null && dataset.trees.isEmpty()) {
            drawSigil(g, x + w / 2, y + 44);
            g.drawCenteredString(font, tr("天赋树框架已就绪"), x + w / 2, y + 108, C_TEXT);
            List<DLine> lines = new ArrayList<>();
            addWrapped(lines, tr("这里还没有任何天赋内容。整合包作者可以点击「作者编辑」，用可视化面板创建天赋页与节点，并把数据保存到 config/irontalents/talents.json。"), w, C_MUTED, 0, 0);
            lines.add(new DLine("", C_TEXT, 0, 4));
            lines.add(new DLine(tr("玩家提示"), C_ACCENT, 0, 0));
            addWrapped(lines, tr("· 学习天赋需要天赋点，点数由整合包通过指令或脚本发放。"), w, 0xFFDAD2EE, 0, 0);
            addWrapped(lines, tr("· 点击已配置的节点可在右侧查看详情。"), w, 0xFFDAD2EE, 0, 0);
            renderLines(g, lines, x, y + 128, x + w, 510);
            return;
        }
        if (tree == null) {
            g.drawString(font, tr("请从左侧选择一个天赋页。"), x, y + 4, C_MUTED, false);
            return;
        }
        box(g, x, y, 44, 44, 8, 0xFF0E0B18, C_ACCENT_DEEP);
        drawItemIcon(g, tree.icon, x + 22, y + 22, 26);
        String tname = tree.name == null || tree.name.isBlank() ? tree.id : tree.name;
        List<String> nl = wrapLines(tname, w - 54);
        int ty = y + 2;
        for (int i = 0; i < Math.min(2, nl.size()); i++) {
            g.drawString(font, nl.get(i), x + 52, ty, C_TEXT, true);
            ty += 10;
        }
        g.drawString(font, tree.id, x + 52, ty + 2, C_DIM, false);

        int by = y + 54;
        g.fill(x, by, x + w, by + 1, 0x772E2745);
        List<DLine> lines = new ArrayList<>();
        if (tree.description != null && !tree.description.isBlank()) {
            addWrapped(lines, tree.description, w, 0xFFDCD3F1, 0, 0);
            lines.add(new DLine("", C_TEXT, 0, 4));
        }
        int owned = ownedCount(tree);
        lines.add(new DLine(tr("已学节点  %s / %s", owned, tree.talents.size()), C_TEXT, C_GOLD, 0));
        lines.add(new DLine(tr("可用天赋点  %s", TalentClientState.points), C_TEXT, C_GOLD, 0));
        lines.add(new DLine(tr("已投入点数  %s", TalentClientState.spent), C_TEXT, C_GOLD, 0));
        lines.add(new DLine("", C_TEXT, 0, 5));
        lines.add(new DLine(tr("操作提示"), C_ACCENT, 0, 0));
        addWrapped(lines, tr("· 点击节点查看名称、效果、前置与学习按钮。"), w, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 拖动空白处平移，滚轮缩放，点「居中」恢复视图。"), w, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 学习后节点会亮起；多级天赋可继续点击升级。"), w, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 右上角「重置天赋」可返还全部已投入的点数。"), w, C_MUTED, 0, 0);
        renderLines(g, lines, x, by + 10, x + w, 514);
    }

    private void drawEditorPanel(GuiGraphics g, float mx, float my) {
        int x = DETAIL_X + 12;
        int w = DETAIL_W - 24;
        g.drawString(font, tr("作者编辑"), x, DETAIL_Y + 11, C_GOLD, true);
        String status = savePending ? tr("保存中…") : dirty ? tr("● 未保存") : tr("已同步");
        int statusColor = savePending ? C_ACCENT : dirty ? C_RED : C_DIM;
        g.drawString(font, status, x + w - font.width(status), DETAIL_Y + 11, statusColor, false);
        g.fill(x, DETAIL_Y + 26, x + w, DETAIL_Y + 27, 0x662E2745);

        TalentTree tree = curTree();
        TalentNode node = curNode();
        if (tree == null) {
            g.drawString(font, tr("请先点击左下角「+ 新建天赋页」。"), x, DETAIL_Y + 38, C_MUTED, false);
            return;
        }
        if (node == null) {
            drawPageEditor(g, mx, my, tree, x, w);
        } else {
            drawNodeEditor(g, mx, my, tree, node, x, w);
        }
    }

    private void drawPageEditor(GuiGraphics g, float mx, float my, TalentTree tree, int x, int w) {
        detailScroll = 0;
        detailMaxScroll = 0;
        detailContentHeight = 0;
        int y = DETAIL_Y + 32;
        g.drawString(font, tr("页 ID：%s", tree.id), x, y, C_DIM, false);
        y += 18;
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
        y += 28;
        g.fill(x, y, x + w, y + 1, 0x662E2745);
        y += 10;
        List<DLine> lines = new ArrayList<>();
        lines.add(new DLine(tr("编辑指南"), C_ACCENT, 0, 0));
        addWrapped(lines, tr("· 点选画布上的节点，可在右侧编辑它的名称、图标、消耗、等级、描述与效果。"), w, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 右侧内容较多时，在面板内滚动鼠标滚轮查看；效果用可视化卡片编辑，高级作者可用「效果 JSON」。"), w, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 直接拖动节点可调整布局；坐标也可在右侧手动输入。"), w, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 点左下角「+ 新天赋」添加节点。"), w, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 点「连接前置」进入连线模式：先点子天赋，再依次点它的前置节点；再次点击源节点结束。"), w, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 点「保存」会把整份数据集写入 config/irontalents/talents.json，并立刻同步给在线玩家。"), w, C_MUTED, 0, 0);
        addWrapped(lines, tr("· 「放弃」会丢弃本次未保存的修改并退出编辑。"), w, C_MUTED, 0, 0);
        int endY = renderLines(g, lines, x, y, x + w, tree.talents.isEmpty() ? 350 : 510);
        if (tree.talents.isEmpty()) {
            actionButton(g, mx, my, "new_node_panel", x, Math.max(endY + 12, 370), w, 28, tr("+ 添加第一个天赋"), STYLE_GOLD, true);
        }
        if (!TalentClientState.errors.isEmpty()) {
            g.drawString(font, tr("数据文件有错误"), x, DETAIL_Y + DETAIL_H - 22, C_RED, false);
        }
    }

    private void drawNodeEditor(GuiGraphics g, float mx, float my, TalentTree tree, TalentNode node, int x, int w) {
        int top = DETAIL_Y + 30;
        int bottom = LEARN_BUTTON_Y - 4;
        detailScroll = clampInt(detailScroll, 0, Math.max(0, detailMaxScroll));
        hitClip = new int[]{top, bottom};
        int sx1 = Math.round(uiOffX + (DETAIL_X + 4) * uiScale);
        int sy1 = Math.round(uiOffY + top * uiScale);
        int sx2 = Math.round(uiOffX + (DETAIL_X + DETAIL_W - 4) * uiScale);
        int sy2 = Math.round(uiOffY + bottom * uiScale);
        g.enableScissor(sx1, sy1, sx2, sy2);

        int contentStart = top + 2;
        int y = contentStart - detailScroll;
        g.drawString(font, tr("ID：%s", node.id), x, y, C_DIM, false);
        y += 16;

        drawLabel(g, tr("名称"), x, y + 5);
        drawField(g, mx, my, "node.name", x + 42, y, w - 42, 18);
        y += 24;

        drawLabel(g, tr("图标"), x, y + 5);
        int chooseW = 40;
        drawField(g, mx, my, "node.icon", x + 42, y, w - 42 - chooseW - 4, 18);
        actionButton(g, mx, my, "pick_icon_node", x + w - chooseW, y, chooseW, 18,
                tr("选择"), STYLE_GHOST, true);
        y += 24;

        drawLabel(g, tr("消耗"), x, y + 5);
        drawField(g, mx, my, "node.cost", x + 34, y, 46, 18);
        drawLabel(g, tr("等级"), x + 92, y + 5);
        drawField(g, mx, my, "node.maxRank", x + 126, y, w - 126, 18);
        y += 24;

        drawLabel(g, "X", x, y + 5);
        drawField(g, mx, my, "node.x", x + 14, y, 52, 18);
        drawLabel(g, "Y", x + 76, y + 5);
        drawField(g, mx, my, "node.y", x + 92, y, 52, 18);
        y += 26;

        drawLabel(g, tr("效果描述"), x, y + 5);
        y += 13;
        drawField(g, mx, my, "node.effectDesc", x, y, w, 18);
        y += 27;

        drawLabel(g, tr("作者描述"), x, y + 5);
        y += 13;
        drawField(g, mx, my, "node.desc0", x, y, w, 18);
        y += 20;
        drawField(g, mx, my, "node.desc1", x, y, w, 18);
        y += 20;
        drawField(g, mx, my, "node.desc2", x, y, w, 18);
        y += 27;

        g.drawString(font, tr("效果"), x, y + 5, C_ACCENT, true);
        int addW = 84, jsonW = 64;
        int addX = x + w - addW;
        int jsonX = addX - 4 - jsonW;
        actionButton(g, mx, my, "add_effect", addX, y, addW, 18,
                "+ " + tr("添加效果"), STYLE_PRIMARY, true);
        actionButton(g, mx, my, "edit_effects_json", jsonX, y, jsonW, 18,
                tr("效果 JSON"), STYLE_GHOST, true);
        y += 24;
        if (node.effects.isEmpty()) {
            List<String> hint = wrapLines(tr("还没有效果。点「+ 添加效果」选择属性、法术、标签或指令。"), w);
            for (int hi = 0; hi < Math.min(2, hint.size()); hi++) {
                g.drawString(font, trimToWidth(hint.get(hi), w), x, y, C_DIM, false);
                y += 11;
            }
            y += 8;
        } else {
            for (int i = 0; i < node.effects.size(); i++) {
                y = drawEffectCard(g, mx, my, node, i, node.effects.get(i), x, y, w);
                y += 6;
            }
        }

        drawLabel(g, tr("前置"), x, y + 5);
        y += 13;
        if (node.requires.isEmpty()) {
            List<String> hintLines = wrapLines(tr("无（起点天赋）。用左下角「连接前置」添加。"), w);
            for (int hi = 0; hi < Math.min(2, hintLines.size()); hi++) {
                g.drawString(font, trimToWidth(hintLines.get(hi), w), x, y, C_DIM, false);
                y += 11;
            }
            y += 4;
        } else {
            for (Requirement req : node.requires) {
                TalentNode target = tree.findNode(req.id);
                if (target == null) {
                    g.drawString(font, trimToWidth(tr("缺失：%s", req.id), w), x, y, C_RED, false);
                } else {
                    String nm = target.name == null || target.name.isBlank() ? target.id : target.name;
                    String rankSuffix = req.rank > 1 ? tr(" · %s 级", req.rank) : "";
                    g.drawString(font, trimToWidth(tr("· %s%s", nm, rankSuffix), w), x, y, 0xFFDCD3F1, false);
                }
                y += 11;
            }
            y += 4;
        }

        detailContentHeight = (y + detailScroll) - contentStart;
        detailMaxScroll = Math.max(0, detailContentHeight - (bottom - top - 2));
        if (scrollToNewEffect) {
            scrollToNewEffect = false;
            detailScroll = detailMaxScroll;
        }
        detailScroll = clampInt(detailScroll, 0, detailMaxScroll);
        hitClip = null;
        g.disableScissor();

        if (detailMaxScroll > 0) {
            int trackTop = top + 2;
            int trackH = bottom - top - 6;
            int thumbH = Math.max(18, trackH * (bottom - top) / Math.max(1, detailContentHeight));
            int thumbY = trackTop + (trackH - thumbH) * detailScroll / Math.max(1, detailMaxScroll);
            g.fill(DETAIL_X + DETAIL_W - 6, trackTop, DETAIL_X + DETAIL_W - 3, trackTop + trackH, 0x55241E38);
            g.fill(DETAIL_X + DETAIL_W - 6, thumbY, DETAIL_X + DETAIL_W - 3, thumbY + thumbH, C_ACCENT_DEEP);
        }

        boolean armed = node.id.equals(deleteArmedFor);
        actionButton(g, mx, my, "delete_node", x, LEARN_BUTTON_Y, w, 28,
                armed ? tr("再次点击确认删除") : tr("删除此天赋"), STYLE_DANGER, true);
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
        boolean spell = TalentEffect.SPELL.equals(type);
        boolean tag = TalentEffect.TAG.equals(type);
        boolean cmd = TalentEffect.COMMAND.equals(type);
        int h = attr ? 106 : spell ? 58 : tag ? 46 : cmd ? 68 : 50;
        box(g, x, y, w, h, 6, 0xC7100D1C, 0xFF3D3358);
        String label;
        int badgeColor;
        if (attr) { label = tr("属性"); badgeColor = C_CYAN; }
        else if (spell) { label = tr("法术"); badgeColor = C_ACCENT; }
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
        } else if (spell) {
            String id = effect.str("spell", "");
            String name = id.isEmpty() ? tr("选择法术…") : spellName(id);
            String detail = id.isEmpty() ? tr("点击搜索已启用的法术") : id;
            pickerTrigger(g, mx, my, "pick_spell:" + index, name, detail,
                    x + 6, y + 22, w - 12, 30, id.isEmpty() ? C_MUTED : C_TEXT);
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
            if (key.endsWith(".tag")) return "irontalents:example";
            if (key.endsWith(".command")) return "say %player% unlocked a talent";
            if (key.endsWith(".revoke")) return tr("可留空");
            return "0";
        }
        if (key.endsWith(".name") || key.endsWith(".desc") || key.matches("node.desc[0-2]")) return tr("未填写");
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
            case TalentEffect.SPELL -> out.add(tr("解锁法术：%s", spellName(effect.str("spell", "?"))));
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

    private String spellName(String id) {
        try {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            AbstractSpell spell = rl == null ? null : SpellRegistry.getSpell(rl);
            if (spell != null && spell != SpellRegistry.none()) {
                String name = spell.getSpellName();
                if (name != null && !name.isBlank()) {
                    // Iron's registers spell names as "spell.<namespace>.<path>" in its lang files.
                    String key = "spell." + rl.getNamespace() + "." + rl.getPath();
                    String translated = Language.getInstance().getOrDefault(key, name);
                    return translated == null || translated.isBlank() ? name : translated;
                }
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

    private static void fillRoundedRect(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        if (r == 0) {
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
        if (r <= 0) return;
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.floor(Math.sqrt((double) r * r - (double) dy * dy));
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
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

    private static final class Star {
        final float x;
        final float y;
        final int size;
        final float phase;
        final float alpha;

        Star(float x, float y, int size, float phase, float alpha) {
            this.x = x;
            this.y = y;
            this.size = size;
            this.phase = phase;
            this.alpha = alpha;
        }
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
