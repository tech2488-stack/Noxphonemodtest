package dev.phonemod.phone.apps;

import dev.phonemod.phone.ui.G;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

public final class CalculatorApp extends BaseApp {
   private static final String[] KEYS = {
      "AC", "±", "%", "÷", "7", "8", "9", "×", "4", "5", "6", "−", "1", "2", "3", "+", "0", "", ".", "="
   };
   private static final String[] TOOLS = {"Normal", "Stacks of 64", "Stacks of 16", "To Nether", "To Overworld"};
   private static final int ORANGE = 0xFFFF9F0A;
   private static final MathContext PRECISION = new MathContext(12, RoundingMode.HALF_UP);
   private BigDecimal left;
   private String operator = "";
   private String display = "0";
   private String expression = "";
   private String conversion = "";
   private int tool;
   private boolean fresh = true;

   public CalculatorApp() {
      super("calculator", "Calculator");
   }

   @Override
   public String description() {
      return "Do the math, count stacks and convert X or Z between dimensions.";
   }

   @Override
   public String developer() {
      return "NoxPhone+";
   }

   @Override
   public String category() {
      return "Utilities";
   }

   @Override
   public int splashColor() {
      return 0xFF000000;
   }

   @Override
   public boolean lightStatusBar() {
      return true;
   }

   @Override
   public boolean supportsTablet() { return true; }

   @Override
   public boolean animates() {
      return moving(System.nanoTime());
   }

   @Override
   protected void draw(G g, int mx, int my, float pt) {
      g.fill(0, 0, G.W, G.H, 0xFF000000);
      g.right(g.ellipsize(expression, G.W - 24, 0.8F), G.W - 12, 42, 0xFFAAAAAE, 0.8F);
      float size = Math.min(3.2F, (G.W - 24) / Math.max(1F, g.width(display, 1F, false)));
      g.right(display, G.W - 12, 94 - size * 9, -1, size);
      g.round(8, 110, G.W - 16, 24, 12, 0xFF1C1C1E);
      g.text(TOOLS[tool] + "  ›", 16, 118, ORANGE, 0.63F);
      g.right(g.ellipsize(conversion, G.W - 97, 0.65F), G.W - 16, 118, -1, 0.65F);
      this.hit(8, 110, G.W - 16, 24, this::nextMode);

      for (int i = 0; i < KEYS.length; i++) {
         if (i == 17) continue;
         String key = KEYS[i];
         int step = (G.W - 12) / 4;
         int x = (G.W - step * 4 + 4) / 2 + i % 4 * step;
         int y = 148 + i / 4 * 43;
         int width = (i == 16 ? 2 : 1) * step - 4;
         boolean active = fresh && operator.equals(key);
         int bg = active ? -1 : i % 4 == 3 ? ORANGE : i < 3 ? 0xFFA5A5A5 : 0xFF333333;
         int fg = active ? ORANGE : i < 3 ? 0xFF000000 : -1;
         g.round(x, y, width, 38, 19, bg);
         g.center(key, x + (step - 4) / 2, y + 12, fg, i == 0 ? 1.2F : 1.6F);
         this.hit(x, y, width, 38, () -> enter(key));
      }
   }

   @Override
   public boolean charTyped(char ch) {
      if ("0123456789.+-*/%=".indexOf(ch) < 0) return false;
      enter(switch (ch) {
         case '*' -> "×";
         case '/' -> "÷";
         case '-' -> "−";
         default -> String.valueOf(ch);
      });
      return true;
   }

   @Override
   public boolean keyPressed(int key, int mods) {
      //? if >=26.2 {
      /*if (key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) enter("=");
      else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_DELETE) enter("AC");
      else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE && !fresh) {
      *///?} else {
      if (key == 257 || key == 335) enter("=");
      else if (key == 261) enter("AC");
      else if (key == 259 && !fresh) {
      //?}
         display = display.length() <= 1 ? "0" : display.substring(0, display.length() - 1);
         if (display.equals("-")) display = "0";
         updateConversion();
      } else return false;
      return true;
   }

   String display() {
      return display;
   }

   String conversion() {
      return conversion;
   }

   private static String format(BigDecimal value) {
      value = value.round(PRECISION).stripTrailingZeros();
      if (value.precision() - value.scale() > 12 || value.scale() > 12) return value.toString();
      return value.toPlainString();
   }

   void nextMode() {
      tool = (tool + 1) % TOOLS.length;
      updateConversion();
   }

   private void updateConversion() {
      if (tool == 0 || display.equals("Error")) {
         conversion = "";
         return;
      }
      BigDecimal value = new BigDecimal(display);
      if (tool <= 2) {
         conversion = stacks(value, tool == 1 ? 64 : 16);
      } else {
         conversion = format(convert(value, tool == 3));
      }
   }

   static String stacks(BigDecimal value, int size) {
      if (value.signum() < 0 || value.stripTrailingZeros().scale() > 0 || value.compareTo(BigDecimal.valueOf(999999999999L)) > 0) return "—";
      long n = value.longValue();
      return n / size + (n / size == 1 ? " stack" : " stacks") + (n % size == 0 ? "" : " + " + n % size);
   }

   static BigDecimal convert(BigDecimal value, boolean nether) {
      BigDecimal ratio = BigDecimal.valueOf(8);
      return nether ? value.divide(ratio, 0, RoundingMode.FLOOR) : value.multiply(ratio);
   }

   void enter(String key) {
      if (key.equals("AC") || display.equals("Error")) {
         display = "0";
         expression = operator = "";
         left = null;
         fresh = true;
      }
      try {
         if (key.equals(".") || Character.isDigit(key.charAt(0))) {
            if (fresh) {
               display = "0";
               if (left == null) expression = "";
            }
            fresh = false;
            if (key.equals(".")) {
               if (!display.contains(".")) display += ".";
            } else if (display.replace("-", "").replace(".", "").length() < 12) {
               if (display.equals("0") || display.equals("-0")) display = display.substring(0, display.length() - 1);
               display += key;
            }
         } else if (key.equals("±")) {
            if (fresh && left != null) display = "0";
            display = display.startsWith("-") ? display.substring(1) : "-" + display;
            fresh = display.contains("E");
         } else if (key.equals("%")) {
            BigDecimal percent = new BigDecimal(display).movePointLeft(2);
            if (operator.equals("+") || operator.equals("−")) percent = left.multiply(percent);
            display = format(percent);
            fresh = left == null;
         } else if (!key.equals("AC")) {
            if (left != null && (!fresh || key.equals("="))) {
               BigDecimal right = new BigDecimal(display);
               expression = format(left) + " " + operator + " " + display + " =";
               display = format(switch (operator) {
                  case "+" -> left.add(right, PRECISION);
                  case "−" -> left.subtract(right, PRECISION);
                  case "×" -> left.multiply(right, PRECISION);
                  default -> left.divide(right, PRECISION);
               });
            }
            if (key.equals("=")) {
               left = null;
               operator = "";
            } else {
               left = new BigDecimal(display);
               operator = key;
               expression = display + " " + key;
            }
            fresh = true;
         }
      } catch (ArithmeticException e) {
         display = "Error";
         expression = operator = "";
         left = null;
         fresh = true;
      }
      updateConversion();
   }
}
