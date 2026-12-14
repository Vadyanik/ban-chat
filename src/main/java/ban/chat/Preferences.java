package ban.chat;

import static ban.chat.BanChat.*;

import java.util.*;
import net.minecraft.client.gui.components.EditBox;

final class Preferences extends Panel {
  final Inbox parent;
  int tab, x, y, w;
  EditBox manual;

  Preferences(Inbox parent) {
    this.parent = parent;
  }

  @Override
  protected void init() {
    super.init();
    w = Math.min(380, r - l - 24);
    x = (r + l - w) / 2;
    y = top + 58;
    if (tab == 1) {
      var v = opts.voice;
      box(x, y + 34, w, "Постоянный пароль", v.fixedPassword, 24)
          .setResponder(s -> v.fixedPassword = s);
      box(x, y + 70, w, "{group}   {password}", v.template, 170).setResponder(s -> v.template = s);
      manual = box(x, y + 106, w - 58, "Пароль текущей группы", "", 64);
    } else if (tab == 2) {
      box(x, y + 13, w, "msg", book.command, 32)
          .setResponder(
              s -> {
                if (s.matches("[A-Za-z0-9_:-]+")) {
                  book.command = s;
                  dirty = true;
                }
              });
      box(x, y + 48, w, "Привет | Спасибо", String.join(" | ", opts.quick), 512)
          .setResponder(s -> opts.quick = parts(s));
      box(x, y + 83, w, "Слова через |", String.join(" | ", opts.mask), 512)
          .setResponder(s -> opts.mask = parts(s));
    } else if (tab == 3) {
      box(x, y + 17, w, "[{peer} ➜ Вы]: {text}", book.incoming, 180)
          .setResponder(
              s -> {
                book.incoming = s;
                dirty = true;
              });
      box(x, y + 55, w, "[Вы ➜ {peer}]: {text}", book.outgoing, 180)
          .setResponder(
              s -> {
                book.outgoing = s;
                dirty = true;
              });
    }
  }

  List<String> parts(String s) {
    return Arrays.stream(s.split("[|]")).map(String::strip).filter(v -> !v.isEmpty()).toList();
  }

  void option(int pos, String title, boolean on, Runnable act) {
    button(
        x + (pos % 2) * (w / 2 + 2),
        y + pos / 2 * 23,
        w / 2 - 2,
        title + (on ? "  ✓" : "  –"),
        title,
        on,
        act);
  }

  @Override
  void paint() {
    center("BAN CHAT    /    Настройки", (r + l) / 2, top + 10, FG);
    String[] tabs = {"Вид", "Голос", "Сообщения", "Сервер"};
    for (int i = 0; i < 4; i++) {
      int n = i;
      button(
          x + i * w / 4,
          top + 28,
          w / 4 - 2,
          tabs[i],
          "",
          tab == i,
          () -> {
            tab = n;
            rebuildWidgets();
          });
    }
    if (tab == 0) {
      option(0, "Звук", opts.sound, () -> opts.sound = !opts.sound);
      option(1, "Уведомления", opts.popups, () -> opts.popups = !opts.popups);
      option(2, "Счётчик", opts.counter, () -> opts.counter = !opts.counter);
      option(3, "Скрыть превью", opts.discreet, () -> opts.discreet = !opts.discreet);
      option(4, "Головы Mojang", opts.heads, () -> opts.heads = !opts.heads);
      option(5, "Компактный список", opts.compact, () -> opts.compact = !opts.compact);
      option(6, "Скрыть ЛС в чате", opts.hideChat, () -> opts.hideChat = !opts.hideChat);
      button(
          x + w / 2 + 2,
          y + 69,
          w / 2 - 2,
          "Стиль • " + List.of("Telegram", "Discord", "Персик").get(Math.floorMod(opts.theme, 3)),
          "",
          true,
          () -> opts.theme = (opts.theme + 1) % 3);
      button(
          x,
          y + 92,
          w / 2 - 2,
          "Баннер • " + opts.popupSeconds + " с",
          "",
          false,
          () -> opts.popupSeconds = opts.popupSeconds == 3 ? 5 : opts.popupSeconds == 5 ? 10 : 3);
      button(
          x + w / 2 + 2,
          y + 92,
          w / 2 - 2,
          "История • " + opts.maxMessages,
          "Лимит сообщений на диалог",
          false,
          () ->
              opts.maxMessages =
                  opts.maxMessages == 250 ? 1000 : opts.maxMessages == 1000 ? 5000 : 250);
    } else if (tab == 1) {
      var v = opts.voice;
      button(
          x,
          y,
          w,
          "Пароль новой группы   /   "
              + switch (v.passwordMode) {
                case DIGITS_4 -> "4 цифры";
                case DIGITS_6 -> "6 цифр";
                case PHRASE -> "3 слова";
                case FIXED -> "Постоянный";
              },
          "Сменить способ генерации",
          true,
          () -> v.passwordMode = Voice.PasswordMode.values()[(v.passwordMode.ordinal() + 1) % 4]);
      text("Постоянный пароль • до 24 символов", x, y + 22, MUTED);
      text("Приглашение • {group} {password} {members}", x, y + 58, MUTED);
      text("Пароль текущей группы • на этот сеанс", x, y + 94, MUTED);
      button(
          x + w - 54,
          y + 106,
          54,
          "Задать",
          "",
          false,
          () -> {
            status(
                Voice.supplyPassword(manual.getValue())
                    ? "Пароль задан"
                    : "Проверьте группу и пароль");
            manual.setValue("");
          });
    } else if (tab == 2) {
      text("Команда ЛС на этом сервере • без /", x, y, MUTED);
      text("Быстрые фразы • разделитель |", x, y + 36, MUTED);
      text("Маскировать слова • разделитель |", x, y + 71, MUTED);
      button(
          x,
          y + 108,
          w,
          "Скопировать путь к истории сервера",
          "",
          false,
          () -> {
            minecraft.keyboardHandler.setClipboard((file == null ? root : file).toString());
            status("Путь скопирован");
          });
    } else {
      text("Входящие • {peer} — ник, {text} — сообщение", x, y, MUTED);
      text("Исходящие • время в начале не указывайте", x, y + 40, MUTED);
      text("Пустое поле оставляет автоопределение", x, y + 80, MUTED);
      option(10, "Кнопка ЛС", opts.chatButton, () -> opts.chatButton = !opts.chatButton);
      button(
          x + w / 2 + 2,
          y + 115,
          w / 2 - 2,
          "Пауза • " + opts.cooldownMillis + " мс",
          "Между отправками",
          false,
          () ->
              opts.cooldownMillis =
                  opts.cooldownMillis == 1500 ? 3000 : opts.cooldownMillis == 3000 ? 5000 : 1500);
    }
    button(x, b - 27, w, "Готово", "Сохранить и вернуться", true, this::onClose);
  }

  @Override
  public void removed() {
    Store.save(settings, opts);
    save();
  }

  @Override
  public void onClose() {
    minecraft.gui.setScreen(parent);
  }
}
