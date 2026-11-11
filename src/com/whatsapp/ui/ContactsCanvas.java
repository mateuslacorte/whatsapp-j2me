package com.whatsapp.ui;

import com.whatsapp.i18n.Text;
import com.whatsapp.model.Contact;
import com.whatsapp.net.BaileysBridgeClient;
import com.whatsapp.protocol.Jid;
import com.whatsapp.storage.ChatStore;
import com.whatsapp.util.StringUtil;

import javax.microedition.lcdui.*;
import java.util.Vector;

/**
 * WhatsApp Contacts screen opened from "Novo Chat" ("New Chat").
 * Allows searching WhatsApp contacts by name or phone number, selecting a contact,
 * or entering a phone number that is not in the WhatsApp contacts list.
 */
public class ContactsCanvas extends Canvas implements CommandListener {

    private static final int ACTION_ROWS = 2; // 0: Search, 1: Dial unsaved number

    private ScreenController controller;
    private int selectedIndex = 0;
    private int topIndex = 0;
    private int rowHeight = 52;
    private int headerHeight = Theme.getHeaderHeight(true);
    private boolean isLoading = false;
    private String searchQuery = "";
    private Vector filteredContacts = new Vector();
    private long lastActionTime = 0;

    private Command selectCmd;
    private Command searchCmd;
    private Command clearSearchCmd;
    private Command dialCmd;
    private Command refreshCmd;
    private Command backCmd;

    public ContactsCanvas(ScreenController controller) {
        this.controller = controller;

        selectCmd = new Command(Text.get("Selecionar"), Command.ITEM, 1);
        searchCmd = new Command(Text.get("Buscar Contato"), Command.SCREEN, 2);
        clearSearchCmd = new Command(Text.get("Limpar Busca"), Command.SCREEN, 3);
        dialCmd = new Command(Text.get("Digitar Número"), Command.SCREEN, 4);
        refreshCmd = new Command(Text.get("Atualizar"), Command.SCREEN, 5);
        backCmd = new Command(Text.get("Voltar"), Command.BACK, 6);

        updateCommands();
        setCommandListener(this);

        onShow();
    }

    private void updateCommands() {
        removeCommand(selectCmd);
        removeCommand(searchCmd);
        removeCommand(clearSearchCmd);
        removeCommand(dialCmd);
        removeCommand(refreshCmd);
        removeCommand(backCmd);

        addCommand(selectCmd);
        addCommand(searchCmd);
        if (searchQuery != null && searchQuery.length() > 0) {
            addCommand(clearSearchCmd);
        }
        addCommand(dialCmd);
        addCommand(refreshCmd);
        addCommand(backCmd);
    }

    public void onShow() {
        filterLocalContacts();
        if (!filteredContacts.isEmpty() && selectedIndex < ACTION_ROWS) {
            selectedIndex = ACTION_ROWS;
        }
        repaint();
        loadContactsFromServer(searchQuery);
    }

    public void refresh() {
        filterLocalContacts();
        repaint();
    }

    private synchronized void filterLocalContacts() {
        Vector all = ChatStore.getInstance().getDirectoryContacts();
        Vector res = new Vector();
        String q = searchQuery != null ? searchQuery.trim().toLowerCase() : "";
        String qDigits = extractDigits(q);

        for (int i = 0; i < all.size(); i++) {
            Contact c = (Contact) all.elementAt(i);
            if (c == null || c.getJid() == null) continue;
            if (q.length() == 0) {
                res.addElement(c);
            } else {
                String name = c.getName() != null ? c.getName().toLowerCase() : "";
                String user = c.getJid().getUser() != null ? c.getJid().getUser().toLowerCase() : "";
                boolean matchName = name.indexOf(q) >= 0;
                boolean matchPhone = (qDigits.length() > 0 && user.indexOf(qDigits) >= 0) || user.indexOf(q) >= 0;
                if (matchName || matchPhone) {
                    res.addElement(c);
                }
            }
        }
        filteredContacts = res;
    }

    public void loadContactsFromServer(final String query) {
        if (isLoading) return;
        isLoading = true;
        repaint();
        new Thread(new Runnable() {
            public void run() {
                try {
                    Vector remote = BaileysBridgeClient.getInstance().fetchContacts(query);
                    if (remote != null && query != null && query.trim().length() > 0) {
                        synchronized (ContactsCanvas.this) {
                            if (query.trim().equals(searchQuery)) {
                                filterLocalContacts();
                                // Ensure all remote results are included
                                for (int i = 0; i < remote.size(); i++) {
                                    Contact rc = (Contact) remote.elementAt(i);
                                    if (!containsContact(filteredContacts, rc)) {
                                        filteredContacts.addElement(rc);
                                    }
                                }
                            }
                        }
                    } else {
                        filterLocalContacts();
                    }
                } catch (Exception ignored) {
                } finally {
                    isLoading = false;
                    repaint();
                }
            }
        }).start();
    }

    private boolean containsContact(Vector list, Contact target) {
        if (list == null || target == null || target.getJid() == null) return false;
        String u = target.getJid().getUser();
        for (int i = 0; i < list.size(); i++) {
            Contact c = (Contact) list.elementAt(i);
            if (c != null && c.getJid() != null && u.equals(c.getJid().getUser())) {
                return true;
            }
        }
        return false;
    }

    protected void paint(Graphics g) {
        int width = getWidth();
        int height = getHeight();

        // 1. WhatsApp Dark Teal Header
        String sub = (searchQuery != null && searchQuery.length() > 0)
            ? (Text.get("Busca: ") + searchQuery)
            : Text.get("CONTATOS");
        Theme.drawWhatsAppHeader(g, width, headerHeight, Text.get("Novo Chat"), sub);

        // 2. List Background
        g.setColor(Theme.COLOR_LIST_BG);
        g.fillRect(0, headerHeight, width, height - headerHeight);

        int totalRows = ACTION_ROWS + filteredContacts.size();
        if (selectedIndex >= totalRows) selectedIndex = totalRows - 1;
        if (selectedIndex < 0) selectedIndex = 0;

        int visibleRows = (height - headerHeight) / rowHeight;
        if (visibleRows <= 0) visibleRows = 1;

        if (selectedIndex >= topIndex + visibleRows) {
            topIndex = selectedIndex - visibleRows + 1;
        }
        if (selectedIndex < topIndex) {
            topIndex = selectedIndex;
        }

        int y = headerHeight;
        for (int i = topIndex; i < totalRows && y < height; i++) {
            boolean isSelected = (i == selectedIndex);
            if (isSelected) {
                g.setColor(Theme.COLOR_SELECTION);
                g.fillRect(0, y, width, rowHeight);
            }

            int avatarX = 12;
            int avatarY = y + 7;
            int avatarSize = 38;
            int textX = avatarX + avatarSize + 12;
            int maxTextW = width - textX - 15;

            if (i == 0) {
                // Action Row 0: Search Contact
                g.setColor(Theme.COLOR_HEADER_DARK);
                g.fillArc(avatarX, avatarY, avatarSize, avatarSize, 0, 360);
                g.setColor(Theme.COLOR_WHITE);
                // Magnifying glass icon
                int cx = avatarX + 16;
                int cy = avatarY + 15;
                g.drawArc(cx - 6, cy - 6, 12, 12, 0, 360);
                g.drawArc(cx - 5, cy - 5, 10, 10, 0, 360);
                g.drawLine(cx + 4, cy + 4, cx + 10, cy + 10);
                g.drawLine(cx + 3, cy + 4, cx + 9, cy + 10);

                g.setFont(Theme.FONT_CHAT_TITLE);
                g.setColor(Theme.COLOR_TEXT_MAIN);
                String title = (searchQuery != null && searchQuery.length() > 0)
                    ? truncate(Text.get("Busca: ") + searchQuery, Theme.FONT_CHAT_TITLE, maxTextW)
                    : truncate(Text.get("Buscar contato"), Theme.FONT_CHAT_TITLE, maxTextW);
                g.drawString(title, textX, y + 8, Graphics.TOP | Graphics.LEFT);

                g.setFont(Theme.FONT_CHAT_MSG);
                g.setColor(Theme.COLOR_TEXT_MUTED);
                String desc = (searchQuery != null && searchQuery.length() > 0)
                    ? truncate(Text.get("OK para alterar ou limpar"), Theme.FONT_CHAT_MSG, maxTextW)
                    : truncate(Text.get("Pesquisar por nome ou número"), Theme.FONT_CHAT_MSG, maxTextW);
                g.drawString(desc, textX, y + 28, Graphics.TOP | Graphics.LEFT);
            } else if (i == 1) {
                // Action Row 1: Dial Unsaved Number
                g.setColor(0x067A46);
                g.fillArc(avatarX, avatarY, avatarSize, avatarSize, 0, 360);
                g.setColor(Theme.COLOR_WHITE);
                // Plus (+) icon
                int midX = avatarX + (avatarSize / 2);
                int midY = avatarY + (avatarSize / 2);
                g.fillRect(midX - 7, midY - 1, 15, 3);
                g.fillRect(midX - 1, midY - 7, 3, 15);

                g.setFont(Theme.FONT_CHAT_TITLE);
                g.setColor(Theme.COLOR_TEXT_MAIN);
                String title = truncate(Text.get("Digitar número"), Theme.FONT_CHAT_TITLE, maxTextW);
                g.drawString(title, textX, y + 8, Graphics.TOP | Graphics.LEFT);

                g.setFont(Theme.FONT_CHAT_MSG);
                g.setColor(Theme.COLOR_TEXT_MUTED);
                String desc = truncate(Text.get("Conversar com número não salvo"), Theme.FONT_CHAT_MSG, maxTextW);
                g.drawString(desc, textX, y + 28, Graphics.TOP | Graphics.LEFT);
            } else {
                // Contact Row
                Contact c = (Contact) filteredContacts.elementAt(i - ACTION_ROWS);

                g.setColor(Theme.COLOR_PRIMARY_TEAL);
                g.fillArc(avatarX, avatarY, avatarSize, avatarSize, 0, 360);
                g.setColor(Theme.COLOR_WHITE);

                String displayName = c.getName();
                if (displayName == null || displayName.trim().length() == 0) {
                    displayName = c.getJid().getUser();
                }
                displayName = StringUtil.formatPhoneNumber(displayName);

                String initial = displayName.length() > 0 ? displayName.substring(0, 1).toUpperCase() : "?";
                g.setFont(Theme.FONT_CHAT_TITLE);
                g.drawString(initial, avatarX + (avatarSize / 2), avatarY + 10, Graphics.TOP | Graphics.HCENTER);

                g.setFont(Theme.FONT_CHAT_TITLE);
                g.setColor(Theme.COLOR_TEXT_MAIN);
                String drawName = truncate(displayName, Theme.FONT_CHAT_TITLE, maxTextW);
                g.drawString(drawName, textX, y + 8, Graphics.TOP | Graphics.LEFT);

                g.setFont(Theme.FONT_CHAT_MSG);
                g.setColor(Theme.COLOR_TEXT_MUTED);
                String phone = StringUtil.formatPhoneNumber(c.getJid().getUser());
                String drawPhone = truncate(phone, Theme.FONT_CHAT_MSG, maxTextW);
                g.drawString(drawPhone, textX, y + 28, Graphics.TOP | Graphics.LEFT);
            }

            // Divider Line
            g.setColor(Theme.COLOR_DIVIDER);
            g.drawLine(textX, y + rowHeight - 1, width, y + rowHeight - 1);

            y += rowHeight;
        }

        // Empty contacts state message below the 2 action rows
        if (filteredContacts.isEmpty() && y < height - 24) {
            g.setColor(Theme.COLOR_TEXT_MUTED);
            g.setFont(Theme.FONT_CHAT_MSG);
            int msgY = y + Math.max(16, (height - y) / 2 - 10);
            if (isLoading) {
                g.drawString(Text.get("Carregando contatos..."), width / 2, msgY, Graphics.TOP | Graphics.HCENTER);
            } else if (searchQuery != null && searchQuery.length() > 0) {
                g.drawString(Text.get("Nenhum contato encontrado"), width / 2, msgY, Graphics.TOP | Graphics.HCENTER);
            } else {
                g.drawString(Text.get("Nenhum contato sincronizado"), width / 2, msgY, Graphics.TOP | Graphics.HCENTER);
            }
        }

        // Scroll indicator
        if (totalRows > visibleRows) {
            int availableH = height - headerHeight;
            int barH = Math.max(16, availableH * visibleRows / totalRows);
            int barY = headerHeight + ((availableH - barH) * topIndex / (totalRows - visibleRows));
            g.setColor(0xCCCCCC);
            g.fillRect(width - 4, barY, 3, barH);
        }
    }

    private String truncate(String s, Font f, int maxW) {
        if (s == null) return "";
        if (f.stringWidth(s) <= maxW) return s;
        String res = s;
        while (res.length() > 3 && f.stringWidth(res + "...") > maxW) {
            res = res.substring(0, res.length() - 1);
        }
        return res + "...";
    }

    protected void keyPressed(int keyCode) {
        int gameAction = getGameAction(keyCode);
        int totalRows = ACTION_ROWS + filteredContacts.size();

        if (gameAction == UP) {
            if (selectedIndex > 0) {
                selectedIndex--;
                repaint();
            }
        } else if (gameAction == DOWN) {
            if (selectedIndex < totalRows - 1) {
                selectedIndex++;
                repaint();
            }
        } else if (gameAction == LEFT) {
            selectedIndex = Math.max(0, selectedIndex - 5);
            repaint();
        } else if (gameAction == RIGHT) {
            selectedIndex = Math.min(totalRows - 1, selectedIndex + 5);
            repaint();
        } else if (gameAction == FIRE || keyCode == -5 || keyCode == 10) {
            activateSelectedRow();
        } else if (keyCode == -11 || keyCode == 27) {
            if (searchQuery != null && searchQuery.length() > 0) {
                applySearch("");
            } else {
                controller.showChatList();
            }
        }
    }

    protected void pointerPressed(int x, int y) {
        if (y < headerHeight) {
            return;
        }
        int clickedRow = topIndex + (y - headerHeight) / rowHeight;
        int totalRows = ACTION_ROWS + filteredContacts.size();
        if (clickedRow >= 0 && clickedRow < totalRows) {
            selectedIndex = clickedRow;
            repaint();
            activateSelectedRow();
        }
    }

    private void activateSelectedRow() {
        long now = System.currentTimeMillis();
        if (now - lastActionTime < 500) {
            return;
        }
        lastActionTime = now;

        if (selectedIndex == 0) {
            showSearchDialog();
        } else if (selectedIndex == 1) {
            showDialNumberDialog();
        } else {
            int contactIdx = selectedIndex - ACTION_ROWS;
            if (contactIdx >= 0 && contactIdx < filteredContacts.size()) {
                Contact c = (Contact) filteredContacts.elementAt(contactIdx);
                ChatStore.getInstance().addDirectoryContact(c);
                controller.showConversation(c);
            }
        }
    }

    public void commandAction(Command c, Displayable d) {
        if (c == selectCmd) {
            activateSelectedRow();
        } else if (c == searchCmd) {
            showSearchDialog();
        } else if (c == clearSearchCmd) {
            applySearch("");
        } else if (c == dialCmd) {
            showDialNumberDialog();
        } else if (c == refreshCmd) {
            loadContactsFromServer(searchQuery);
        } else if (c == backCmd) {
            controller.showChatList();
        }
    }

    private void applySearch(String query) {
        this.searchQuery = query != null ? query.trim() : "";
        updateCommands();
        filterLocalContacts();
        if (!filteredContacts.isEmpty()) {
            selectedIndex = ACTION_ROWS;
        } else {
            selectedIndex = 0;
        }
        topIndex = 0;
        repaint();
        loadContactsFromServer(this.searchQuery);
    }

    private void showSearchDialog() {
        final Form form = new Form(Text.get("Buscar Contato"));
        final TextField queryField = new TextField(Text.get("Nome ou número:"), searchQuery != null ? searchQuery : "", 40, TextField.ANY);
        form.append(queryField);

        final Command okCmd = new Command(Text.get("Buscar"), Command.OK, 1);
        final Command clearCmd = new Command(Text.get("Limpar Busca"), Command.ITEM, 2);
        final Command cancelCmd = new Command(Text.get("Cancelar"), Command.CANCEL, 3);
        form.addCommand(okCmd);
        if (searchQuery != null && searchQuery.length() > 0) {
            form.addCommand(clearCmd);
        }
        form.addCommand(cancelCmd);

        form.setCommandListener(new CommandListener() {
            public void commandAction(Command cmd, Displayable disp) {
                if (cmd == okCmd) {
                    applySearch(queryField.getString());
                } else if (cmd == clearCmd) {
                    applySearch("");
                }
                controller.setDisplayable(ContactsCanvas.this);
            }
        });
        controller.setDisplayable(form);
    }

    private void showDialNumberDialog() {
        String prefillPhone = "";
        if (searchQuery != null && searchQuery.length() > 0) {
            String digits = extractDigits(searchQuery);
            if (digits.length() >= 8) {
                prefillPhone = digits;
            }
        }

        final Form form = new Form(Text.get("Digitar Número"));
        final TextField phoneField = new TextField(Text.get("Numero com DDD (ex: 5511999998888):"), prefillPhone, 25, TextField.PHONENUMBER);
        final TextField nameField = new TextField(Text.get("Nome do Contato:"), "", 30, TextField.ANY);
        form.append(phoneField);
        form.append(nameField);

        final Command okCmd = new Command(Text.get("Abrir Chat"), Command.OK, 1);
        final Command cancelCmd = new Command(Text.get("Cancelar"), Command.CANCEL, 2);
        form.addCommand(okCmd);
        form.addCommand(cancelCmd);

        form.setCommandListener(new CommandListener() {
            public void commandAction(Command cmd, Displayable disp) {
                if (cmd == okCmd) {
                    String digits = extractDigits(phoneField.getString());
                    String name = nameField.getString() != null ? nameField.getString().trim() : "";
                    if (digits.length() > 0) {
                        Jid jid = Jid.of(digits + "@s.whatsapp.net");
                        if (name.length() == 0) {
                            Contact existingDir = ChatStore.getInstance().findDirectoryContact(jid);
                            if (existingDir != null && existingDir.getName() != null && existingDir.getName().length() > 0) {
                                name = existingDir.getName();
                            } else {
                                name = StringUtil.formatPhoneNumber(digits);
                            }
                        }
                        Contact c = new Contact(jid, name, "");
                        ChatStore.getInstance().addDirectoryContact(c);
                        controller.showConversation(c);
                        return;
                    }
                }
                controller.setDisplayable(ContactsCanvas.this);
            }
        });
        controller.setDisplayable(form);
    }

    private static String extractDigits(String s) {
        if (s == null) return "";
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= '0' && ch <= '9') {
                sb.append(ch);
            }
        }
        return sb.toString();
    }
}
