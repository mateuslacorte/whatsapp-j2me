package com.whatsapp.ui;

import com.whatsapp.i18n.Text;

import com.whatsapp.storage.AccountStore;

import javax.microedition.lcdui.*;

/**
 * Settings Screen.
 * Displays fixed server status (MacBook IP) and profile configurations.
 */
public class SettingsScreen extends Form implements CommandListener {

    private ScreenController controller;

    private TextField nameField;
    private TextField deviceIdField;
    private StringItem serverInfoItem;
    private StringItem cryptoStatusItem;
    private Command saveCmd;
    private Command checkUpdateCmd;
    private Command rePairCmd;
    private Command backCmd;

    public SettingsScreen(ScreenController controller) {
        super(Text.get("Configurações WhatsApp"));
        this.controller = controller;

        AccountStore acc = AccountStore.getInstance();

        nameField = new TextField(Text.get("Nome de exibição:"), acc.getPushName(), 30, TextField.ANY);
        deviceIdField = new TextField(Text.get("ID do Aparelho:"), acc.getDeviceId(), 30, TextField.ANY);
        serverInfoItem = new StringItem(Text.get("Servidor Baileys:"), acc.getBaseUrl());
        cryptoStatusItem = new StringItem(Text.get("Criptografia:"), Text.get("AES-256 Ativa"));

        append(nameField);
        append(deviceIdField);
        append(serverInfoItem);
        append(cryptoStatusItem);

        saveCmd = new Command(Text.get("Salvar"), Command.OK, 1);
        checkUpdateCmd = new Command(Text.get("Verificar Atualização"), Command.ITEM, 2);
        rePairCmd = new Command(Text.get("Novo QR Code"), Command.ITEM, 3);
        backCmd = new Command(Text.get("Voltar"), Command.BACK, 4);

        addCommand(saveCmd);
        addCommand(checkUpdateCmd);
        addCommand(rePairCmd);
        addCommand(backCmd);

        setCommandListener(this);
    }

    public void commandAction(Command c, Displayable d) {
        if (c == saveCmd) {
            AccountStore acc = AccountStore.getInstance();
            acc.setPushName(nameField.getString().trim());
            acc.setDeviceId(deviceIdField.getString().trim());
            acc.save();
            controller.showChatList();
        } else if (c == checkUpdateCmd) {
            controller.checkAppUpdate(true);
        } else if (c == rePairCmd) {
            AccountStore acc = AccountStore.getInstance();
            acc.setRegistered(false);
            acc.save();
            controller.showQRCodeScreen();
        } else if (c == backCmd) {
            controller.showChatList();
        }
    }
}
