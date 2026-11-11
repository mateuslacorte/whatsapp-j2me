package com.whatsapp.ui;

import com.whatsapp.i18n.Text;
import com.whatsapp.ota.UpdateInfo;

import javax.microedition.lcdui.*;
import java.util.Vector;

/**
 * Custom Canvas-rendered modal popup for OTA update notification from Orbit.
 * Elegant dark-card UI styled after WhatsApp/Orbit aesthetic with rounded corners,
 * teal header, version pill, action buttons, and full keypad/touch support.
 * Designed to fit seamlessly across all J2ME/BlackBerry resolutions without text overflow.
 */
public class UpdatePopupCanvas extends Canvas implements CommandListener {

    public interface UpdateActionListener {
        void onUpdateAccepted(UpdateInfo info);
        void onUpdateDismissed();
    }

    private Displayable parentScreen;
    private UpdateInfo updateInfo;
    private String currentVersion;
    private UpdateActionListener listener;

    // Focused button: 0 = "Atualizar" (Update), 1 = "Mais tarde" (Later)
    private int selectedButton = 0;

    private Command updateCmd;
    private Command laterCmd;

    // Hit-box coordinates for touch clicks
    private int btnUpdateX, btnUpdateY, btnUpdateW, btnUpdateH;
    private int btnLaterX, btnLaterY, btnLaterW, btnLaterH;

    public UpdatePopupCanvas(Displayable parentScreen, UpdateInfo updateInfo, String currentVersion, UpdateActionListener listener) {
        this.parentScreen = parentScreen;
        this.updateInfo = updateInfo;
        this.currentVersion = currentVersion;
        this.listener = listener;

        updateCmd = new Command(Text.get("Atualizar ").trim(), Command.OK, 1);
        laterCmd = new Command(Text.get("Mais tarde"), Command.BACK, 2);

        addCommand(updateCmd);
        addCommand(laterCmd);
        setCommandListener(this);
    }

    private Vector wrapText(String text, Font font, int maxWidth) {
        Vector lines = new Vector();
        if (text == null || text.length() == 0) return lines;
        int len = text.length();
        int start = 0;

        while (start < len) {
            int end = start;
            int lastSpace = -1;
            while (end < len) {
                char c = text.charAt(end);
                if (c == '\n') {
                    break;
                }
                if (c == ' ') {
                    lastSpace = end;
                }
                int curWidth = font.substringWidth(text, start, (end + 1) - start);
                if (curWidth > maxWidth) {
                    if (lastSpace > start) {
                        end = lastSpace;
                    }
                    break;
                }
                end++;
            }
            if (end == start) end = start + 1;
            String line = text.substring(start, end);
            lines.addElement(line.trim());
            start = end;
            if (start < len && (text.charAt(start) == ' ' || text.charAt(start) == '\n')) {
                start++;
            }
        }
        if (lines.isEmpty()) lines.addElement(text);
        return lines;
    }

    protected void paint(Graphics g) {
        int width = getWidth();
        int height = getHeight();

        // 1. Semi-translucent dark backdrop overlay
        g.setColor(0x101518);
        g.fillRect(0, 0, width, height);

        // 2. Responsive Card Dimensions
        // On BlackBerry landscape (e.g. 320x240), use generous width and compact height
        int cardMarginX = (width <= 240) ? 6 : (width <= 320 ? 10 : 16);
        int cardW = width - (cardMarginX * 2);
        if (cardW > 340) {
            cardW = 340;
            cardMarginX = (width - cardW) / 2;
        }

        // Compact font choice if screen is very short (<= 240px)
        boolean isCompactHeight = height <= 250;
        Font titleFont = isCompactHeight ? Theme.FONT_CHAT_TITLE : Theme.FONT_HEADER_TITLE;
        Font bodyFont = isCompactHeight ? Theme.FONT_TIMESTAMP : Theme.FONT_CHAT_MSG;
        Font subFont = Theme.FONT_TIMESTAMP;

        int titleFontH = titleFont.getHeight();
        int bodyFontH = bodyFont.getHeight();
        int subFontH = subFont.getHeight();

        int cardHeaderH = isCompactHeight ? 32 : 38;

        // Wrap message text dynamically according to card width
        int textMaxW = cardW - 16;
        String msgMain = Text.get("Uma nova versão do WhatsApp") + " " + Text.get("está disponível no Orbit!");
        Vector mainLines = wrapText(msgMain, bodyFont, textMaxW);

        String msgSub = Text.get("Abra o Orbit para atualizar o app.");
        Vector subLines = wrapText(msgSub, subFont, textMaxW);

        // Determine button layout (side by side vs stacked)
        int totalBtnW = cardW - 20;
        int btnGap = 8;
        int singleBtnW = (totalBtnW - btnGap) / 2;
        Font btnFont = Theme.FONT_CHAT_TITLE;
        int laterTextW = btnFont.stringWidth(Text.get("Mais tarde"));
        int updateTextW = btnFont.stringWidth(Text.get("Atualizar ").trim());
        boolean sideBySide = singleBtnW >= Math.max(laterTextW, updateTextW) + 12;

        int btnH = isCompactHeight ? 24 : 28;
        int btnAreaH = sideBySide ? btnH : (btnH * 2 + 6);

        int pillH = isCompactHeight ? 18 : 22;
        int spacing = isCompactHeight ? 4 : 8;

        int contentBodyH = spacing // top pad
                + pillH
                + spacing // gap
                + (mainLines.size() * (bodyFontH + 2))
                + (isCompactHeight ? 2 : 4)
                + (subLines.size() * (subFontH + 2))
                + spacing // gap before buttons
                + btnAreaH
                + (isCompactHeight ? 6 : 10); // bottom pad

        int cardH = cardHeaderH + contentBodyH;
        if (cardH > height - 8) {
            cardH = height - 8;
        }

        int cardX = cardMarginX;
        int cardY = (height - cardH) / 2;

        // Draw Card Shadow / Border
        g.setColor(0x0a221f);
        g.fillRoundRect(cardX - 1, cardY - 1, cardW + 2, cardH + 2, 12, 12);

        // Draw Card Body
        g.setColor(Theme.COLOR_WHITE);
        g.fillRoundRect(cardX, cardY, cardW, cardH, 12, 12);

        // Draw Card Header (WhatsApp Classic Teal)
        g.setColor(Theme.COLOR_PRIMARY_TEAL);
        g.fillRoundRect(cardX, cardY, cardW, cardHeaderH + 6, 12, 12);
        g.fillRect(cardX, cardY + 10, cardW, cardHeaderH - 10);

        // Header Title & Orbit Badge
        int badgeW = 40;
        int badgeH = isCompactHeight ? 15 : 18;
        int badgeX = cardX + cardW - badgeW - 8;
        int badgeY = cardY + (cardHeaderH - badgeH) / 2;

        g.setColor(0x067A46); // Emerald Green Accent
        g.fillRoundRect(badgeX, badgeY, badgeW, badgeH, 6, 6);
        g.setColor(Theme.COLOR_WHITE);
        g.setFont(Theme.FONT_BADGE);
        g.drawString("ORBIT", badgeX + (badgeW / 2), badgeY + 1, Graphics.TOP | Graphics.HCENTER);

        // Title text in header (clipped or fitted before badge)
        g.setFont(titleFont);
        g.setColor(Theme.COLOR_WHITE);
        String headerTitle = Text.get("Atualização Disponível");
        int maxTitleW = (badgeX - 6) - (cardX + 8);
        if (titleFont.stringWidth(headerTitle) > maxTitleW) {
            // Compact title for small screens
            headerTitle = "Atualização";
        }
        int titleY = cardY + (cardHeaderH - titleFontH) / 2;
        g.drawString(headerTitle, cardX + 8, titleY, Graphics.TOP | Graphics.LEFT);

        // Content Area Starting Y
        int contentY = cardY + cardHeaderH + spacing;

        // Version Comparison Pill
        String currentV = (currentVersion != null && currentVersion.length() > 0) ? "v" + currentVersion : "";
        String remoteV = (updateInfo != null && updateInfo.getVersion() != null) ? "v" + updateInfo.getVersion() : "Nova";
        String verPill = currentV.length() > 0 ? (currentV + "  ➔  " + remoteV) : remoteV;
        if (updateInfo != null && updateInfo.getSize() != null && updateInfo.getSize().length() > 0) {
            String sizeStr = updateInfo.getSize();
            if (cardW >= 240) {
                verPill += " (" + sizeStr + ")";
            }
        }

        g.setFont(Theme.FONT_CHAT_TITLE);
        int pillTextW = Theme.FONT_CHAT_TITLE.stringWidth(verPill);
        int pillW = Math.min(cardW - 16, pillTextW + 14);
        int pillX = cardX + (cardW - pillW) / 2;

        g.setColor(0xE8F5E9); // Light WhatsApp mint
        g.fillRoundRect(pillX, contentY, pillW, pillH, 8, 8);
        g.setColor(Theme.COLOR_PRIMARY_TEAL);
        g.drawRoundRect(pillX, contentY, pillW, pillH, 8, 8);
        int pillTextY = contentY + (pillH - Theme.FONT_CHAT_TITLE.getHeight()) / 2;
        g.drawString(verPill, pillX + (pillW / 2), pillTextY, Graphics.TOP | Graphics.HCENTER);

        contentY += pillH + spacing;

        // Message Body Lines
        g.setColor(Theme.COLOR_TEXT_MAIN);
        g.setFont(bodyFont);
        for (int i = 0; i < mainLines.size(); i++) {
            String line = (String) mainLines.elementAt(i);
            g.drawString(line, cardX + (cardW / 2), contentY, Graphics.TOP | Graphics.HCENTER);
            contentY += bodyFontH + 2;
        }

        contentY += (isCompactHeight ? 1 : 3);

        // Message Subtitle Lines
        g.setColor(Theme.COLOR_TEXT_MUTED);
        g.setFont(subFont);
        for (int i = 0; i < subLines.size(); i++) {
            String line = (String) subLines.elementAt(i);
            g.drawString(line, cardX + (cardW / 2), contentY, Graphics.TOP | Graphics.HCENTER);
            contentY += subFontH + 2;
        }

        // Buttons: Bottom-anchored inside card
        int btnBottomMargin = isCompactHeight ? 6 : 10;
        if (sideBySide) {
            int btnY = cardY + cardH - btnH - btnBottomMargin;

            // Later Button (Left)
            btnLaterX = cardX + 10;
            btnLaterY = btnY;
            btnLaterW = singleBtnW;
            btnLaterH = btnH;

            // Update Button (Right - Primary)
            btnUpdateX = btnLaterX + singleBtnW + btnGap;
            btnUpdateY = btnY;
            btnUpdateW = singleBtnW;
            btnUpdateH = btnH;
        } else {
            // Stacked buttons
            btnUpdateW = totalBtnW;
            btnUpdateH = btnH;
            btnUpdateX = cardX + 10;
            btnUpdateY = cardY + cardH - (btnH * 2 + 5) - btnBottomMargin;

            btnLaterW = totalBtnW;
            btnLaterH = btnH;
            btnLaterX = cardX + 10;
            btnLaterY = btnUpdateY + btnUpdateH + 5;
        }

        // Draw "Mais tarde" (Dismiss) Button
        boolean laterFocused = (selectedButton == 1);
        if (laterFocused) {
            g.setColor(0xE0E0E0);
            g.fillRoundRect(btnLaterX, btnLaterY, btnLaterW, btnLaterH, 6, 6);
            g.setColor(Theme.COLOR_TEXT_MAIN);
            g.drawRoundRect(btnLaterX, btnLaterY, btnLaterW, btnLaterH, 6, 6);
        } else {
            g.setColor(0xF0F2F5);
            g.fillRoundRect(btnLaterX, btnLaterY, btnLaterW, btnLaterH, 6, 6);
            g.setColor(Theme.COLOR_DIVIDER);
            g.drawRoundRect(btnLaterX, btnLaterY, btnLaterW, btnLaterH, 6, 6);
        }
        g.setFont(btnFont);
        g.setColor(laterFocused ? Theme.COLOR_TEXT_MAIN : Theme.COLOR_TEXT_MUTED);
        int textYLater = btnLaterY + (btnLaterH - btnFont.getHeight()) / 2;
        g.drawString(Text.get("Mais tarde"), btnLaterX + (btnLaterW / 2), textYLater, Graphics.TOP | Graphics.HCENTER);

        // Draw "Atualizar" (Update) Button
        boolean updateFocused = (selectedButton == 0);
        if (updateFocused) {
            g.setColor(0x067A46);
            g.fillRoundRect(btnUpdateX, btnUpdateY, btnUpdateW, btnUpdateH, 6, 6);
            g.setColor(Theme.COLOR_ACCENT_GREEN);
            g.drawRoundRect(btnUpdateX - 1, btnUpdateY - 1, btnUpdateW + 2, btnUpdateH + 2, 6, 6);
        } else {
            g.setColor(Theme.COLOR_PRIMARY_TEAL);
            g.fillRoundRect(btnUpdateX, btnUpdateY, btnUpdateW, btnUpdateH, 6, 6);
        }
        g.setFont(btnFont);
        g.setColor(Theme.COLOR_WHITE);
        int textYUpdate = btnUpdateY + (btnUpdateH - btnFont.getHeight()) / 2;
        g.drawString(Text.get("Atualizar ").trim(), btnUpdateX + (btnUpdateW / 2), textYUpdate, Graphics.TOP | Graphics.HCENTER);
    }

    protected void keyPressed(int keyCode) {
        int gameAction = getGameAction(keyCode);
        if (gameAction == LEFT) {
            if (selectedButton != 1) {
                selectedButton = 1; // Later
                repaint();
            }
        } else if (gameAction == RIGHT) {
            if (selectedButton != 0) {
                selectedButton = 0; // Update
                repaint();
            }
        } else if (gameAction == UP || gameAction == DOWN) {
            selectedButton = (selectedButton == 0) ? 1 : 0;
            repaint();
        } else if (gameAction == FIRE || keyCode == -5 || keyCode == 10) {
            triggerAction();
        }
    }

    protected void pointerPressed(int x, int y) {
        if (x >= btnUpdateX && x <= btnUpdateX + btnUpdateW && y >= btnUpdateY && y <= btnUpdateY + btnUpdateH) {
            selectedButton = 0;
            repaint();
            triggerAction();
        } else if (x >= btnLaterX && x <= btnLaterX + btnLaterW && y >= btnLaterY && y <= btnLaterY + btnLaterH) {
            selectedButton = 1;
            repaint();
            triggerAction();
        }
    }

    private void triggerAction() {
        if (selectedButton == 0) {
            if (listener != null) {
                listener.onUpdateAccepted(updateInfo);
            }
        } else {
            if (listener != null) {
                listener.onUpdateDismissed();
            }
        }
    }

    public void commandAction(Command c, Displayable d) {
        if (c == updateCmd) {
            selectedButton = 0;
            triggerAction();
        } else if (c == laterCmd) {
            selectedButton = 1;
            triggerAction();
        }
    }

    public Displayable getParentScreen() {
        return parentScreen;
    }
}
