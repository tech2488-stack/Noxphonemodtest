package dev.phonemod.phone.apps;

import com.google.gson.reflect.TypeToken;
import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Sounds;
import dev.phonemod.phone.data.Json;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.ui.Theme;
import dev.phonemod.phone.ui.TextField;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

public final class NotesApp extends BaseApp {
   private static final int YELLOW = -1727222;
   private List<NotesApp.Note> notes;
   private NotesApp.Note editing;
   private boolean confirmDelete;
   private long caretMoved;
   private final TextField search = new TextField("Search Notes");

   public NotesApp() {
      super("notes", "Notes");
   }

   @Override
   public String description() {
      return "Jot things down";
   }

   @Override
   public boolean supportsLandscape() {
      return true;
   }

   @Override
   public boolean typing() {
      return (this.editing != null && !this.confirmDelete) || this.search.focused;
   }

   @Override
   public int splashColor() {
      return Theme.dark() ? -16777216 : -855305;
   }

   @Override
   protected int pageDepth() {
      return this.editing == null ? 0 : 1;
   }

   @Override
   protected Object pageKey() {
      return this.editing == null ? "list" : this.editing.id;
   }

   private List<NotesApp.Note> notes() {
      if (this.notes == null) {
         this.notes = Json.read(Json.dir().resolve("notes.json"), (new TypeToken<List<NotesApp.Note>>() {}).getType(), null);
         if (this.notes == null) {
            this.notes = new ArrayList<>();
         }
      }

      return this.notes;
   }

   private void save() {
      this.notes().removeIf(n -> n != this.editing && n.text.isBlank());
      Json.writeAsync(Json.dir().resolve("notes.json"), new ArrayList<>(this.notes()));
   }

   private void sort() {
      this.notes().sort((a, b) -> a.pinned != b.pinned ? (a.pinned ? -1 : 1) : Long.compare(b.edited, a.edited));
   }

   @Override
   public boolean back() {
      if (this.confirmDelete) {
         this.confirmDelete = false;
         return true;
      } else if (this.editing != null) {
         this.closeNote();
         return true;
      } else {
         return false;
      }
   }

   @Override
   protected void press(double x, double y) {
      if (this.editing == null) this.search.click(x, y);
   }

   private void closeNote() {
      if (this.editing != null && this.editing.text.isBlank()) {
         this.notes().remove(this.editing);
      }

      this.editing = null;
      this.sort();
      this.save();
      this.scroll = this.scrollTarget = 0.0F;
   }

   private void newNote() {
      NotesApp.Note n = new NotesApp.Note();
      n.id = Long.toHexString(System.nanoTime());
      n.edited = System.currentTimeMillis();
      this.notes().add(0, n);
      this.editing = n;
      this.scroll = this.scrollTarget = 0.0F;
   }

   @Override
   protected void draw(G g, int mx, int my, float pt) {
      if (this.editing != null) {
         this.drawEditor(g);
      } else {
         g.fill(0, 0, G.W, G.H, Theme.dark() ? -16777216 : -855305);
         this.viewTop = 78;
         this.viewBottom = G.H - 30;
         List<NotesApp.Note> list = this.notes();
         this.search.render(g, 10, 54, G.W - 20, 16, 0.68F);
         List<NotesApp.Note> filtered = list.stream()
            .filter(n -> matches(n, this.search.text))
            .toList();
         int y = this.viewTop + 4 - (int)this.scroll;
         g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
         if (!filtered.isEmpty()) {
            int h = filtered.size() * 34;
            g.round(10, y, G.W - 20, h, 10, Theme.card());

            for (int i = 0; i < filtered.size(); i++) {
               NotesApp.Note n = filtered.get(i);
               int ry = y + i * 34;
               String[] lines = n.text.strip().split("\n", 2);
               String title = lines[0].isBlank() ? "New Note" : lines[0];
               String rest = lines.length > 1 ? lines[1].strip().replace('\n', ' ') : "No additional text";
               g.text(g.ellipsize((n.pinned ? "• " : "") + title, G.W - 44, 0.75F), 20.0F, ry + 7, Theme.text(), 0.75F);
               g.text(when(n.edited) + "  " + g.ellipsize(rest, G.W - 90, 0.55F), 20.0F, ry + 19, Theme.sub(), 0.55F);
               if (i < filtered.size() - 1) {
                  g.hline(20, ry + 33, G.W - 30, Theme.line());
               }

               this.hit(10, Math.max(ry, this.viewTop), G.W - 20, 34, () -> {
                  this.editing = n;
                  this.scroll = this.scrollTarget = 0.0F;
               });
            }

            y += h;
         } else {
            g.center(this.search.text.isBlank() ? "No Notes" : "No Matches", G.W / 2.0F, this.viewTop + 60, Theme.sub(), 0.9F);
         }

         this.contentHeight = y + (int)this.scroll - this.viewTop + 10;
         g.unclip();
         g.fill(0, 0, G.W, this.viewTop, Theme.dark() ? -16777216 : -855305);
         g.text("Notes", 12.0F, 26.0F, Theme.text(), 1.6F);
         g.fill(0, G.H - 30, G.W, 30, Theme.dark() ? -267382768 : -168232712);
         g.hline(0, G.H - 30, G.W, Theme.line());
         g.center(filtered.size() + (filtered.size() == 1 ? " Note" : " Notes"), G.W / 2.0F, G.H - 21, Theme.sub(), 0.55F);
         drawCompose(g, G.W - 24, G.H - 26);
         this.hit(G.W - 34, G.H - 30, 34, 24, this::newNote);
      }
   }

   public static boolean matches(Note note, String query) {
      if (query == null || query.isBlank()) return true;
      return note.text.toLowerCase(java.util.Locale.ROOT).contains(query.toLowerCase(java.util.Locale.ROOT));
   }

   private static void drawCompose(G g, int x, int y) {
      g.round(x, y + 3, 12, 12, 3, -1727222);
      g.round(x + 1, y + 4, 10, 10, 2, Theme.dark() ? -15724528 : -460552);

      for (int i = 0; i < 7; i++) {
         g.fill(x + 4 + i, y + 10 - i, 2, 2, -1727222);
      }
   }

   private static String when(long ts) {
      LocalDate d = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate();
      if (d.equals(LocalDate.now())) {
         return Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a"));
      } else {
         return d.equals(LocalDate.now().minusDays(1L)) ? "Yesterday" : d.format(DateTimeFormatter.ofPattern("M/d/yy"));
      }
   }

   private void drawEditor(G g) {
      g.fill(0, 0, G.W, G.H, Theme.dark() ? -16777216 : -1);
      this.viewTop = 42;
      this.viewBottom = G.H - 30;
      int top = this.viewTop;
      g.clip(0, top, G.W, this.viewBottom - top);
      int y = top + 6 - (int)this.scroll;
      g.center(
         Instant.ofEpochMilli(this.editing.edited).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMMM d, yyyy 'at' h:mm a")),
         G.W / 2.0F,
         y,
         Theme.sub(),
         0.5F
      );
      y += 12;
      String[] paras = this.editing.text.split("\n", -1);
      int lastX = 12;
      int lastY = y;
      boolean first = true;

      for (String para : paras) {
         float size = first ? 1.1F : 0.75F;
         int lh = first ? 13 : 10;

         for (String l : para.isEmpty() ? List.of("") : g.wrap(para, G.W - 24, size)) {
            g.text(l, 12.0F, y, Theme.text(), size);
            lastX = 12 + Math.round(g.width(l, size, size >= 1.2F));
            lastY = y;
            y += lh;
         }

         if (first) {
            y += 2;
         }

         first = false;
      }

      if (this.editing.text.isEmpty()) {
         g.text("Title", 12.0F, top + 18 - (int)this.scroll, Theme.sub(), 1.1F);
      }

      boolean on = (System.currentTimeMillis() - this.caretMoved) % 1000L < 550L;
      if (on) {
         g.fill(this.editing.text.isEmpty() ? 12 : lastX + 1, lastY - 1, 1, paras.length <= 1 ? 13 : 10, -1727222);
      }

      this.contentHeight = y + (int)this.scroll - top + 10;
      g.unclip();
      g.fill(0, 0, G.W, top, Theme.dark() ? -16777216 : -1);
      g.text("<", 8.0F, 22.0F, -1727222, 1.1F);
      g.text("Notes", 17.0F, 23.0F, -1727222, 0.8F);
      this.hit(0, 18, 60, 18, this::closeNote);
      g.right("Done", G.W - 10, 23.0F, -1727222, 0.8F);
      this.hit(G.W - 40, 18, 40, 18, this::closeNote);
      g.fill(0, G.H - 30, G.W, 30, Theme.dark() ? -267382768 : -168232712);
      g.hline(0, G.H - 30, G.W, Theme.line());
      g.text(this.editing.pinned ? "Unpin" : "Pin", 14.0F, G.H - 20, -1727222, 0.7F);
      this.hit(0, G.H - 30, 50, 30, () -> {
         this.editing.pinned = !this.editing.pinned;
         this.save();
         Sounds.play(Sounds.TAP, 1.2F, 0.4F);
      });
      g.image(Ids.of("textures/ui/trash.png"), G.W - 24, G.H - 22, 12.0F, 12.0F, 64, 64, -1727222);
      this.hit(G.W - 34, G.H - 30, 34, 30, () -> this.confirmDelete = true);
      if (this.confirmDelete) {
         g.fill(0, 0, G.W, G.H, 1711276032);
         this.hit(0, 0, G.W, G.H, () -> this.confirmDelete = false);
         int sy = G.H - 92;
         g.round(8, sy, G.W - 16, 46, 12, Theme.dark() ? -265540562 : -117440513);
         g.center("This note will be deleted.", G.W / 2.0F, sy + 8, -7434605, 0.55F);
         g.hline(8, sy + 22, G.W - 16, Theme.line());
         g.center("Delete Note", G.W / 2.0F, sy + 30, -50384, 0.8F);
         this.hit(8, sy + 22, G.W - 16, 24, () -> {
            this.notes().remove(this.editing);
            this.editing = null;
            this.confirmDelete = false;
            this.save();
         });
         g.round(8, sy + 50, G.W - 16, 24, 12, Theme.dark() ? -265540562 : -117440513);
         g.center("Cancel", G.W / 2.0F, sy + 58, -16087809, 0.8F);
         this.hit(8, sy + 50, G.W - 16, 24, () -> this.confirmDelete = false);
      }
   }

   @Override
   public boolean keyPressed(int key, int mods) {
      if (this.editing == null) {
         return this.search.key(key, mods);
      } else if (!this.confirmDelete) {
         //? if >=26.2 {
         /*boolean ctrl = (mods & com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL) != 0 || (mods & com.mojang.blaze3d.platform.InputConstants.MOD_SUPER) != 0;
         *///?} else {
         boolean ctrl = (mods & 2) != 0 || (mods & 8) != 0;
         //?}
         switch (key) {
            //? if >=26.2 {
            /*case com.mojang.blaze3d.platform.InputConstants.KEY_V:
            *///?} else {
            case 86:
            //?}
               if (ctrl) {
                  String c = Minecraft.getInstance().keyboardHandler.getClipboard();
                  if (c != null) {
                     this.type(c);
                  }
               }
               break;
            //? if >=26.2 {
            /*case com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE:
            *///?} else {
            case 256:
            //?}
               this.closeNote();
               break;
            //? if >=26.2 {
            /*case com.mojang.blaze3d.platform.InputConstants.KEY_RETURN:
            case com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER:
            *///?} else {
            case 257:
            case 335:
            //?}
               this.type("\n");
               break;
            //? if >=26.2 {
            /*case com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE:
            *///?} else {
            case 259:
            //?}
               if (this.editing.text.isEmpty()) {
                  return false;
               }

               int cut = this.editing.text.offsetByCodePoints(this.editing.text.length(), -1);
               this.editing.text = this.editing.text.substring(0, cut);
               this.touched();
               Sounds.key(true);
         }

         return true;
      } else {
         return false;
      }
   }

   @Override
   public boolean charTyped(char c) {
      if (this.editing == null) {
         return this.search.chr(c);
      } else if (!this.confirmDelete && c >= ' ' && c != 127) {
         this.type(String.valueOf(c));
         Sounds.key(false);
         return true;
      } else {
         return false;
      }
   }

   private void type(String s) {
      if (this.editing.text.length() + s.length() <= 5000) {
         this.editing.text = this.editing.text + s;
         this.touched();
         this.scrollToEnd();
      }
   }

   private void touched() {
      this.editing.edited = System.currentTimeMillis();
      this.caretMoved = System.currentTimeMillis();
      this.save();
   }

   @Override
   public void onClose() {
      if (this.editing != null) {
         this.save();
      }
   }

   public void demo() {
      if (this.notes().isEmpty()) {
         NotesApp.Note a = new NotesApp.Note();
         a.id = "a";
         a.text = "Base build list\nBeacon, shulker boxes, 4 stacks of quartz";
         a.edited = System.currentTimeMillis();
         a.pinned = true;
         NotesApp.Note b = new NotesApp.Note();
         b.id = "b";
         b.text = "Coords\nStronghold -340 22 1180";
         b.edited = System.currentTimeMillis() - 90000000L;
         this.notes().add(a);
         this.notes().add(b);
         this.editing = null;
      }
   }

   public void openDemo() {
      this.demo();
      this.editing = this.notes().get(0);
   }

   public static final class Note {
      public String id;
      public String text = "";
      public long edited;
      public boolean pinned;
   }
}
