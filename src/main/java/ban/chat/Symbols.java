package ban.chat;

import java.lang.reflect.Proxy;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.MultilineTextField;
import org.slf4j.LoggerFactory;

final class Symbols {
  static AbstractWidget create(
      int right, int bottom, int height, MultilineTextField input, Runnable focus) {
    if (!FabricLoader.getInstance().isModLoaded("symbol-chat")) return null;
    try {
      Class<?> sink = Class.forName("net.replaceitem.symbolchat.SymbolInsertable");
      Class<?> panel = Class.forName("net.replaceitem.symbolchat.gui.SymbolSelectionPanel");
      Object target =
          Proxy.newProxyInstance(
              sink.getClassLoader(),
              new Class<?>[] {sink},
              (self, m, args) -> {
                switch (m.getName()) {
                  case "insertSymbol" -> {
                    input.insertText((String) args[0]);
                    focus.run();
                  }
                  case "focusTextbox" -> focus.run();
                  case "equals" -> {
                    return self == args[0];
                  }
                  case "hashCode" -> {
                    return System.identityHashCode(self);
                  }
                  case "toString" -> {
                    return "Ban Chat";
                  }
                }
                return null;
              });
      var widget =
          (AbstractWidget)
              panel
                  .getConstructor(int.class, int.class, int.class, sink)
                  .newInstance(0, bottom - height, height, target);
      widget.setX(Math.max(0, right - widget.getWidth()));
      widget.visible = true;
      return widget;
    } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
      LoggerFactory.getLogger("BanChat").warn("Symbol Chat panel unavailable", e);
      return null;
    }
  }
}
