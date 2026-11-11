package com.whatsapp;

import com.whatsapp.i18n.Text;

import com.whatsapp.model.ChatMessage;
import com.whatsapp.model.Contact;
import com.whatsapp.net.BaileysBridgeClient;
import com.whatsapp.net.ConnectionListener;
import com.whatsapp.net.SocketConnectionManager;
import com.whatsapp.ota.OTAManager;
import com.whatsapp.ota.UpdateInfo;
import com.whatsapp.protocol.Jid;
import com.whatsapp.protocol.ProtocolTreeNode;
import com.whatsapp.storage.AccountStore;
import com.whatsapp.storage.ChatStore;
import com.whatsapp.ui.*;
import com.whatsapp.voice.VoiceCallManager;

import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.midlet.MIDlet;

/**
 * WhatsApp J2ME MIDlet for BlackBerry and vintage phones.
 */
public class WhatsAppMIDlet extends MIDlet implements ScreenController, ConnectionListener, BaileysBridgeClient.MessageListener, UpdatePopupCanvas.UpdateActionListener {

    private Display display;
    private ChatListCanvas chatListCanvas;
    private ContactsCanvas contactsCanvas;
    private ConversationCanvas currentConversationCanvas;
    private CallScreen currentCallScreen;
    private QRCodeScreen qrCodeScreen;
    private UpdatePopupCanvas currentUpdatePopup;
    private boolean isAppInBackground = false;
    private boolean otaCheckedThisSession = false;

    public WhatsAppMIDlet() {
        display = Display.getDisplay(this);
    }

    protected void startApp() {
        isAppInBackground = false;
        SocketConnectionManager.getInstance().addConnectionListener(this);
        BaileysBridgeClient.getInstance().setMessageListener(this);

        AccountStore acc = AccountStore.getInstance();
        if (!acc.isRegistered()) {
            showQRCodeScreen();
        } else {
            showChatList();
            BaileysBridgeClient.getInstance().startBackgroundSync();
        }

        // Automatic OTA update check on startup in the background
        if (!otaCheckedThisSession) {
            checkAppUpdate(false);
        }
    }

    protected void pauseApp() {
        isAppInBackground = true;
    }

    protected void destroyApp(boolean unconditional) {
        BaileysBridgeClient.getInstance().stopBackgroundSync();
        SocketConnectionManager.getInstance().disconnect();
        VoiceCallManager.getInstance().endCall("App destroyed");
    }

    public void showQRCodeScreen() {
        currentConversationCanvas = null;
        ChatStore.getInstance().setActiveConversation(null);
        if (qrCodeScreen == null) {
            qrCodeScreen = new QRCodeScreen(this);
        } else {
            qrCodeScreen.reset(Text.get("Conecte seu WhatsApp"));
        }
        display.setCurrent(qrCodeScreen);
    }

    public void showRegistration() {
        RegistrationScreen reg = new RegistrationScreen(this);
        display.setCurrent(reg);
    }

    public void showChatList() {
        currentConversationCanvas = null;
        ChatStore.getInstance().setActiveConversation(null);
        if (chatListCanvas == null) {
            chatListCanvas = new ChatListCanvas(this);
        } else {
            chatListCanvas.refresh();
        }
        display.setCurrent(chatListCanvas);
    }

    public void showContacts() {
        currentConversationCanvas = null;
        ChatStore.getInstance().setActiveConversation(null);
        if (contactsCanvas == null) {
            contactsCanvas = new ContactsCanvas(this);
        } else {
            contactsCanvas.onShow();
        }
        display.setCurrent(contactsCanvas);
    }

    public void showConversation(Contact contact) {
        if (contact != null) {
            contact.setUnreadCount(0);
            ChatStore.getInstance().addDirectoryContact(contact);
            ChatStore.getInstance().setActiveConversation(contact.getJid());
            ChatStore.getInstance().clearUnread(contact.getJid());
        }
        currentConversationCanvas = new ConversationCanvas(this, contact);
        display.setCurrent(currentConversationCanvas);
    }

    public void showCallScreen(Jid peerJid, boolean isOutgoing) {
        currentCallScreen = new CallScreen(this, peerJid, isOutgoing);
        display.setCurrent(currentCallScreen);
    }

    public void showSettings() {
        SettingsScreen settings = new SettingsScreen(this);
        display.setCurrent(settings);
    }

    public void setDisplayable(Displayable d) {
        display.setCurrent(d);
    }

    public void exitApp() {
        destroyApp(false);
        notifyDestroyed();
    }

    public void checkAppUpdate(final boolean userTriggered) {
        final String currentVer = getAppProperty("MIDlet-Version");
        otaCheckedThisSession = true;

        OTAManager.checkForUpdate(currentVer, !userTriggered, new OTAManager.UpdateCheckCallback() {
            public void onUpdateFound(final UpdateInfo updateInfo) {
                display.callSerially(new Runnable() {
                    public void run() {
                        Displayable current = display.getCurrent();
                        currentUpdatePopup = new UpdatePopupCanvas(current, updateInfo, currentVer, WhatsAppMIDlet.this);
                        display.setCurrent(currentUpdatePopup);
                    }
                });
            }

            public void onNoUpdate() {
                if (userTriggered) {
                    display.callSerially(new Runnable() {
                        public void run() {
                            Alert alert = new Alert("WhatsApp", Text.get("Você já está usando a versão mais recente!"), null, AlertType.INFO);
                            alert.setTimeout(3000);
                            display.setCurrent(alert);
                        }
                    });
                }
            }

            public void onCheckFailed(final String error) {
                if (userTriggered) {
                    display.callSerially(new Runnable() {
                        public void run() {
                            Alert alert = new Alert(Text.get("Erro"), Text.get("Não foi possível verificar atualizações no Orbit."), null, AlertType.ERROR);
                            alert.setTimeout(3000);
                            display.setCurrent(alert);
                        }
                    });
                }
            }
        });
    }

    // === UpdatePopupCanvas Callbacks ===

    public void onUpdateAccepted(final UpdateInfo info) {
        if (info == null || info.getDownloadUrl() == null || info.getDownloadUrl().length() == 0) {
            onUpdateDismissed();
            return;
        }

        new Thread(new Runnable() {
            public void run() {
                try {
                    // Launch native OTA installer via platformRequest
                    boolean exitNeeded = platformRequest(info.getDownloadUrl());
                    if (exitNeeded) {
                        notifyDestroyed();
                    }
                } catch (Exception e) {
                    display.callSerially(new Runnable() {
                        public void run() {
                            onUpdateDismissed();
                        }
                    });
                }
            }
        }).start();
    }

    public void onUpdateDismissed() {
        if (currentUpdatePopup != null) {
            Displayable parent = currentUpdatePopup.getParentScreen();
            currentUpdatePopup = null;
            if (parent != null) {
                display.setCurrent(parent);
            } else {
                showChatList();
            }
        }
    }

    // === BaileysBridgeClient Callbacks (Background Notifications) ===

    public void onNewMessage(final ChatMessage message) {
        if (message != null) {
            try {
                display.vibrate(250);
            } catch (Throwable ignored) {}
        }

        display.callSerially(new Runnable() {
            public void run() {
                if (currentConversationCanvas != null) {
                    currentConversationCanvas.refresh();
                }
                if (chatListCanvas != null) {
                    chatListCanvas.refresh();
                }
                if (contactsCanvas != null) {
                    contactsCanvas.refresh();
                }

                if (isAppInBackground && message != null && message.getRemoteJid() != null) {
                    Alert alert = new Alert("WhatsApp", message.getRemoteJid().getUser() + ": " + message.getText(), null, AlertType.INFO);
                    alert.setTimeout(3000);
                    display.setCurrent(alert);
                }
            }
        });
    }

    public void onCallReceived(final String callerJid, final String callId) {
        try {
            display.vibrate(1000);
            AlertType.ALARM.playSound(display);
        } catch (Throwable ignored) {}

        display.callSerially(new Runnable() {
            public void run() {
                showCallScreen(Jid.of(callerJid), false);
            }
        });
    }

    public void onSessionDisconnected() {
        System.out.println(">>> [SESSION DISCONNECTED] Returning to QRCodeScreen...");
        display.callSerially(new Runnable() {
            public void run() {
                AccountStore acc = AccountStore.getInstance();
                acc.setRegistered(false);
                acc.save();
                BaileysBridgeClient.getInstance().stopBackgroundSync();
                currentConversationCanvas = null;
                ChatStore.getInstance().setActiveConversation(null);

                if (qrCodeScreen == null) {
                    qrCodeScreen = new QRCodeScreen(WhatsAppMIDlet.this);
                } else {
                    qrCodeScreen.reset(Text.get("Sessão desconectada. Escaneie novamente."));
                }
                display.setCurrent(qrCodeScreen);
            }
        });
    }

    // === ConnectionListener Callbacks ===

    public void onConnected() {}
    public void onDisconnected(String reason) {}
    public void onAuthenticated() {}
    public void onAuthFailed(String reason) {}
    public void onNodeReceived(final ProtocolTreeNode node) {}
    public void onError(String message) {}
}
