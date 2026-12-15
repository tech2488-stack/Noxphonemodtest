package dev.phonemod.phone.apps;

import com.google.gson.reflect.TypeToken;
import dev.phonemod.phone.data.Json;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.ui.TextField;
import dev.phonemod.phone.ui.Theme;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class TasksApp extends BaseApp {
   private static final int BLUE = 0xFF007AFF;
   private final TextField entry = new TextField("New task");
   private Path file;
   private List<Task> tasks;
   private Task editing;
   private Task removed;
   private int removedAt;
   private int completed;

   record Task(String title, boolean done) {}

   public TasksApp() {
      super("tasks", "Tasks");
      this.entry.maxLength = 120;
      this.entry.onSubmit = this::saveTask;
   }

   @Override
   public String description() {
      return "Keep a checklist for builds, materials and errands on this device.";
   }

   @Override
   public String developer() {
      return "NoxPhone+";
   }

   @Override
   public String category() {
      return "Productivity";
   }

   @Override
   public void onOpen() {
      if (this.tasks == null) this.load(Json.dir().resolve("tasks.json"));
   }

   void load(Path path) {
      this.file = path;
      this.tasks = Json.read(path, new TypeToken<List<Task>>() {}.getType(), new ArrayList<>());
      this.tasks.removeIf(t -> t == null || t.title == null || t.title.isBlank());
      this.completed = (int)this.tasks.stream().filter(Task::done).count();
   }

   @Override
   public boolean typing() {
      return this.entry.focused;
   }

   @Override
   public boolean charTyped(char ch) {
      return this.entry.chr(ch);
   }

   @Override
   public boolean keyPressed(int key, int mods) {
      //? if >=26.2 {
      /*if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE && this.entry.focused) return this.back();
      *///?} else {
      if (key == 256 && this.entry.focused) return this.back();
      //?}
      return this.entry.key(key, mods);
   }

   @Override
   public boolean back() {
      if (this.editing == null && !this.entry.focused) return false;
      this.clearEntry();
      return true;
   }

   private void clearEntry() {
      this.editing = null;
      this.entry.text = "";
      this.entry.focused = false;
   }

   private void save() {
      Json.writeAsync(this.file, this.tasks);
   }

   void saveTask(String text) {
      String title = text.strip();
      if (title.isEmpty()) {
         this.entry.text = "";
         this.entry.focused = true;
         return;
      }
      if (title.codePointCount(0, title.length()) > 120 || title.chars().anyMatch(Character::isISOControl)) return;
      if (this.editing == null) {
         this.tasks.addFirst(new Task(title, false));
         this.scroll = this.scrollTarget = 0;
      } else {
         int index = this.indexOf(this.editing);
         if (index >= 0) this.tasks.set(index, new Task(title, this.editing.done));
      }
      this.clearEntry();
      this.save();
   }

   private int indexOf(Task task) {
      for (int i = 0; i < this.tasks.size(); i++) if (this.tasks.get(i) == task) return i;
      return -1;
   }

   void toggle(int index) {
      Task task = this.tasks.get(index);
      this.completed += task.done ? -1 : 1;
      Task updated = new Task(task.title, !task.done);
      this.tasks.set(index, updated);
      if (this.editing == task) this.editing = updated;
      this.save();
   }

   void remove(int index) {
      this.removedAt = index;
      this.removed = this.tasks.remove(index);
      if (this.removed.done) this.completed--;
      if (this.editing == this.removed) this.clearEntry();
      this.save();
   }

   void undo() {
      if (this.removed == null) return;
      this.tasks.add(Math.min(this.removedAt, this.tasks.size()), this.removed);
      if (this.removed.done) this.completed++;
      this.removed = null;
      this.save();
   }

   @Override
   public boolean supportsTablet() { return true; }

   @Override
   public boolean supportsLandscape() { return true; }

   @Override
   public boolean animates() {
      return moving(System.nanoTime());
   }

   @Override
   protected void draw(G g, int mx, int my, float pt) {
      if (this.tasks == null) this.onOpen();
      g.fill(0, 0, G.W, G.H, Theme.bg2());
      g.text("Tasks", 12, 25, BLUE, 1.65F);
      g.right(this.completed + " of " + this.tasks.size(), G.W - 13, 31, Theme.sub(), 0.65F);
      this.entry.render(g, 10, 52, G.W - 58, 22, 0.72F);
      this.hit(10, 52, G.W - 58, 22, () -> this.entry.focused = true);
      this.button(g, this.editing == null ? "Add" : "Save", G.W - 44, 52, 34, 22,
         BLUE, -1, () -> this.saveTask(this.entry.text));

      this.viewTop = 82;
      this.viewBottom = G.H - 41;
      int count = this.tasks.size();
      if (count == 0) g.center(this.entry.focused ? "Type a task, then tap Add" : "No tasks", G.W / 2F, 154, Theme.sub(), 0.85F);
      g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
      for (int i = Math.max(0, (int)this.scroll / 32); i < count; i++) {
         int y = this.viewTop + i * 32 - (int)this.scroll;
         if (y >= this.viewBottom) break;
         int idx = i;
         Task task = this.tasks.get(i);
         g.round(10, y, G.W - 20, 30, 8, Theme.card());
         g.circle(25, y + 15, 7, task.done ? BLUE : Theme.line());
         if (task.done) g.center("✓", 25, y + 11, -1, 0.8F);
         else g.circle(25, y + 15, 5, Theme.card());
         g.text(g.ellipsize(task.title, G.W - 72, 0.7F), 39, y + 11, task.done ? Theme.sub() : Theme.text(), 0.7F);
         g.center("×", G.W - 22, y + 10, Theme.sub(), 0.95F);
         int top = Math.max(y, this.viewTop);
         int h = Math.min(y + 30, this.viewBottom) - top;
         if (h <= 0) continue;
         this.hit(10, top, 26, h, () -> this.toggle(idx));
         this.hit(36, top, G.W - 70, h, () -> {
            this.editing = task;
            this.entry.text = task.title;
            this.entry.focused = true;
         });
         this.hit(G.W - 34, top, 24, h, () -> this.remove(idx));
      }
      g.unclip();
      this.contentHeight = count * 32;
      if (this.removed != null) {
         g.text("Task deleted", 14, G.H - 29, Theme.sub(), 0.63F);
         g.right("Undo", G.W - 14, G.H - 30, BLUE, 0.75F);
         this.hit(G.W - 54, G.H - 38, 44, 22, this::undo);
      } else {
         g.center("Saved on this device", G.W / 2F, G.H - 28, Theme.sub(), 0.6F);
      }
   }
}
