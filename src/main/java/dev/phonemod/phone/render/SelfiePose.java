package dev.phonemod.phone.render;

/**
 * Pure selfie geometry: where the front camera sits for a given head pitch and framing, and where the holding hand
 * grips the phone.
 *
 * <p>Camera space is the player's yaw-aligned local frame in blocks: x = player's left, y = world up,
 * z = horizontal forward, origin at the eye (right-handed). Model space is vanilla's unscaled humanoid model space
 * in pixels: x = player's left, y = down, z = backward (forward is -z); a part rotates vectors by Ry(yRot)·Rx(xRot).
 *
 * <p>Image coordinates are normalised to the visible preview: x = +1 at the right edge, y = +1 at the top edge.
 * The preview is not mirrored, so the right of the image is the camera's right, which is the player's left.
 */
public final class SelfiePose {
   /** Steepest upward look the selfie follows (Minecraft pitch is negative when looking up). */
   public static final double MAX_UP = 75.0;
   /** Steepest downward look the selfie follows. */
   public static final double MAX_DOWN = 55.0;
   /** Eye height above the neck joint the head pivots on, in blocks at scale 1. */
   public static final double EYE_ABOVE_NECK = 0.214;
   /** Head-box centre above the neck joint, in blocks at scale 1. */
   public static final double CENTRE_ABOVE_NECK = 0.234;
   /** The lens aims this far below the head centre (head frame), which frames the face slightly high. */
   public static final double AIM_BELOW_CENTRE = 0.06;
   /** Model pixels per block: the player model is drawn at 15/16. */
   public static final double PX = 16.0 / 0.9375;
   /** Arm box length from the shoulder pivot to the end of the hand, in pixels. */
   public static final double ARM_LENGTH = 10.0;
   /** Arm scale limits: the hand end lands on its target unless that needs more than this. */
   public static final double MIN_STRETCH = 0.6;
   public static final double MAX_STRETCH = 2.5;

   /** Framing steps per side (arrow presses from the centre to the limit). */
   public static final int FRAME_STEPS = 10;
   /** How far one framing step moves the head, as a fraction of the preview's half-width / half-height. */
   public static final double FRAME_STEP = 0.04;
   /** Widest vertical FOV that gets full framing steps; wider lenses move the phone the same distance. */
   public static final double FRAME_FOV = 80.0;
   /** Narrowest preview the framing is sized for (portrait 9:16); wider crops simply move less of their width. */
   public static final double VIEW_ASPECT = 9.0 / 16.0;

   /**
    * Where the hand end grips the phone, in the lens's own frame (blocks at scale 1): toward the holding side of the
    * image, below the lens, and just behind the lens plane, so the hand stays out of the shot and the arm runs from
    * the shoulder out past the frame edge on the holding side. The offset is wide because a Minecraft arm is thick
    * for its reach: closer to the lens, the arm would cover the middle of the shot whenever the shoulder is in it.
    */
   public static final double GRIP_X = 0.4;
   public static final double GRIP_Y = -0.4;
   public static final double GRIP_Z = -0.05;
   /**
    * With the body turned from the head the shoulder moves, and the arm could cross the face; the grip then turns
    * around the lens, up to this many degrees either way, to where the arm hides the least of the face.
    */
   public static final int MAX_TURN = 45;
   private static final int TURN_STEP = 5;

   private SelfiePose() {
   }

   public static double clampPitch(double pitch) {
      return Math.max(-MAX_UP, Math.min(MAX_DOWN, pitch));
   }

   public static int clampFrame(int step) {
      return Math.max(-FRAME_STEPS, Math.min(FRAME_STEPS, step));
   }

   /** Head-box centre relative to the eye in camera space, for a head pitched by {@code pitch} degrees. */
   public static double[] headCentre(double pitch, double s) {
      double pr = Math.toRadians(pitch);
      return new double[]{0.0, (-EYE_ABOVE_NECK + CENTRE_ABOVE_NECK * Math.cos(pr)) * s, CENTRE_ABOVE_NECK * Math.sin(pr) * s};
   }

   /**
    * Centred front camera placement in camera space relative to the eye.
    *
    * @param pitch head pitch in degrees (already clamped)
    * @param side  signed lens offset toward the player's left, blocks at scale 1
    * @param down  lens offset below the head centre along the head's up axis
    * @param fwd   lens offset in front of the head centre along the view direction
    * @return {posX, posY, posZ, targetX, targetY, targetZ}
    */
   public static double[] camera(double pitch, double side, double down, double fwd, double s) {
      double pr = Math.toRadians(pitch);
      // view direction and head up axis, both in the (y, z) plane
      double fy = -Math.sin(pr), fz = Math.cos(pr);
      double uy = Math.cos(pr), uz = Math.sin(pr);
      double[] c = headCentre(pitch, s);
      return new double[]{
         c[0] + side * s,
         c[1] + (fy * fwd - uy * down) * s,
         c[2] + (fz * fwd - uz * down) * s,
         c[0],
         c[1] - uy * AIM_BELOW_CENTRE * s,
         c[2] - uz * AIM_BELOW_CENTRE * s
      };
   }

   /**
    * Front camera shot with framing: the centred placement translated in its own image plane, so the head moves
    * {@code frameX/frameY} steps right/up in the preview while the orientation stays parallel to the centred one.
    *
    * @param vfov   vertical field of view of the pass, degrees
    * @param aspect width / height of the rendered image (the visible preview is assumed no wider than this and
    *               no narrower than {@link #VIEW_ASPECT})
    */
   public static Shot shot(double pitch, double side, double down, double fwd, double s, int frameX, int frameY,
                           double vfov, double aspect) {
      double[] c = camera(pitch, side, down, fwd, s);
      double[] dir = norm(c[3] - c[0], c[4] - c[1], c[5] - c[2]);
      double[] right = norm(-dir[2], 0.0, dir[0]);
      double[] up = cross(right, dir);
      double tanV = Math.tan(Math.toRadians(vfov) / 2.0);
      double tanH = tanV * Math.min(aspect, VIEW_ASPECT);
      double[] head = headCentre(pitch, s);
      double depth = (head[0] - c[0]) * dir[0] + (head[1] - c[1]) * dir[1] + (head[2] - c[2]) * dir[2];
      // the head moves opposite to the lens in the image
      // a wide lens moves the phone as far as the normal one does (less of the frame), so it stays clear of the body
      double reach = frameReach(vfov);
      double tx = -clampFrame(frameX) * FRAME_STEP * reach * depth * tanH;
      double ty = -clampFrame(frameY) * FRAME_STEP * reach * depth * tanV;
      double[] t = {right[0] * tx + up[0] * ty, right[1] * tx + up[1] * ty, right[2] * tx + up[2] * ty};
      return new Shot(
         new double[]{c[0] + t[0], c[1] + t[1], c[2] + t[2]},
         new double[]{c[3] + t[0], c[4] + t[1], c[5] + t[2]},
         dir, right, up, tanV, tanH, head, depth
      );
   }

   /** Fraction of a full step the head moves in the image at this vertical FOV (1 up to {@link #FRAME_FOV}). */
   public static double frameReach(double vfov) {
      return Math.min(1.0, Math.tan(Math.toRadians(FRAME_FOV) / 2.0) / Math.tan(Math.toRadians(vfov) / 2.0));
   }

   /** A placed camera in camera space. {@code depth} is the lens-to-head-centre distance along {@code dir}. */
   public record Shot(double[] pos, double[] target, double[] dir, double[] right, double[] up,
                      double tanV, double tanH, double[] head, double depth) {
      /** Image position of a camera-space point: {x, y, depth}. */
      public double[] project(double[] p) {
         double rx = p[0] - pos[0], ry = p[1] - pos[1], rz = p[2] - pos[2];
         double z = rx * dir[0] + ry * dir[1] + rz * dir[2];
         double x = rx * right[0] + ry * right[1] + rz * right[2];
         double y = rx * up[0] + ry * up[1] + rz * up[2];
         return new double[]{x / (z * tanH), y / (z * tanV), z};
      }

      /** Camera-space point seen at image position (x, y) and the given depth. */
      public double[] point(double x, double y, double z) {
         double a = x * z * tanH, b = y * z * tanV;
         return new double[]{
            pos[0] + dir[0] * z + right[0] * a + up[0] * b,
            pos[1] + dir[1] * z + right[1] * a + up[1] * b,
            pos[2] + dir[2] * z + right[2] * a + up[2] * b
         };
      }

      /**
       * Where the holding hand ends, in camera space: gripping the phone beside the lens (see {@link #GRIP_X}). It is
       * fixed in the lens's frame, so framing moves the hand together with the phone.
       *
       * @param hold +1 when the phone is in the left hand, -1 for the right (the player's left is the image's right)
       */
      public double[] grip(double hold) {
         return grip(hold, 0);
      }

      /** {@link #grip(double)} turned {@code turn} degrees around the lens, at the same distance from it. */
      public double[] grip(double hold, double turn) {
         double a = Math.atan2(GRIP_Y, GRIP_X) + Math.toRadians(turn);
         double reach = Math.hypot(GRIP_X, GRIP_Y);
         double x = reach * Math.cos(a) * hold, y = reach * Math.sin(a);
         return new double[]{
            pos[0] + right[0] * x + up[0] * y + dir[0] * GRIP_Z,
            pos[1] + right[1] * x + up[1] * y + dir[1] * GRIP_Z,
            pos[2] + right[2] * x + up[2] * y + dir[2] * GRIP_Z
         };
      }
   }

   /**
    * Camera-space point (blocks at scale 1, relative to the eye) to model space (pixels), given the head part's
    * pivot (the neck) and its yaw relative to the body.
    */
   public static double[] toModel(double[] p, double headX, double headY, double headZ, double headYRot) {
      double[] r = rotate(0.0, headYRot, p[0] * PX, -(p[1] + EYE_ABOVE_NECK) * PX, -p[2] * PX);
      return new double[]{headX + r[0], headY + r[1], headZ + r[2]};
   }

   /** Model-space point (pixels) back to camera space (blocks at scale 1, relative to the eye). */
   public static double[] fromModel(double[] m, double headX, double headY, double headZ, double headYRot) {
      double[] r = rotate(0.0, -headYRot, m[0] - headX, m[1] - headY, m[2] - headZ);
      return new double[]{r[0] / PX, -r[1] / PX - EYE_ABOVE_NECK, -r[2] / PX};
   }

   /** Rotates {@code v} like a model part: Ry(yRot)·Rx(xRot)·v. */
   public static double[] rotate(double xRot, double yRot, double x, double y, double z) {
      double cx = Math.cos(xRot), sx = Math.sin(xRot);
      double y1 = y * cx - z * sx, z1 = y * sx + z * cx;
      double cy = Math.cos(yRot), sy = Math.sin(yRot);
      return new double[]{x * cy + z1 * sy, y1, -x * sy + z1 * cy};
   }

   /** Rotation that turns a hanging arm (+y) toward the unit direction {@code d}: {xRot, yRot}. */
   public static double[] aimArm(double dx, double dy, double dz) {
      return new double[]{-Math.acos(Math.max(-1.0, Math.min(1.0, dy))), Math.atan2(-dx, -dz)};
   }

   /**
    * Arm pose reaching from the shoulder pivot toward {@code target} (model pixels).
    *
    * @return {xRot, yRot, yScale, distance in pixels}
    */
   public static double[] arm(double shoulderX, double shoulderY, double shoulderZ, double[] target) {
      double dx = target[0] - shoulderX, dy = target[1] - shoulderY, dz = target[2] - shoulderZ;
      double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
      if (dist < 1.0E-6) {
         return new double[]{0.0, 0.0, 1.0, dist};
      }
      double[] rot = aimArm(dx / dist, dy / dist, dz / dist);
      double scale = Math.max(MIN_STRETCH, Math.min(MAX_STRETCH, dist / ARM_LENGTH));
      return new double[]{rot[0], rot[1], scale, dist};
   }

   /**
    * Arm pose holding the phone for this shot: aimed from the shoulder pivot at the grip, using the smallest grip turn
    * (see {@link #MAX_TURN}) that hides the least of the face. Model values are the rendered model's, in pixels.
    *
    * @param pitch head pitch of the shot, degrees
    * @param hold  +1 when the phone is in the left hand, -1 for the right
    * @return {xRot, yRot, yScale, distance in pixels, grip turn in degrees, face samples hidden by the arm}
    */
   public static double[] holdPhone(Shot shot, double pitch, double hold, double shoulderX, double shoulderY,
                                    double shoulderZ, double headX, double headY, double headZ, double headYRot) {
      double[][] face = faceSamples(shot.head(), pitch);
      double[] best = null;
      for (int i = 0; i <= 2 * MAX_TURN / TURN_STEP; i++) {
         // 0, +5, -5, +10, -10, ...
         int turn = (i + 1) / 2 * TURN_STEP * (i % 2 == 1 ? 1 : -1);
         double[] grip = toModel(shot.grip(hold, turn), headX, headY, headZ, headYRot);
         double[] pose = arm(shoulderX, shoulderY, shoulderZ, grip);
         double[][] box = armBox(shoulderX, shoulderY, shoulderZ, pose, hold > 0, headX, headY, headZ, headYRot);
         int hidden = 0;
         for (double[] f : face) {
            double[] ray = {f[0] - shot.pos()[0], f[1] - shot.pos()[1], f[2] - shot.pos()[2]};
            if (hit(shot.pos(), ray, box) < Math.sqrt(ray[0] * ray[0] + ray[1] * ray[1] + ray[2] * ray[2])) {
               hidden++;
            }
         }
         if (best == null || hidden < best[5]) {
            best = new double[]{pose[0], pose[1], pose[2], pose[3], turn, hidden};
            if (hidden == 0) {
               break;
            }
         }
      }
      return best;
   }

   /**
    * The arm with its sleeve layer in camera space: {centre, x axis, y axis, z axis, half sizes}. The box is vanilla's
    * classic arm (-1|-3, -2, -2) 4x12x4 grown by 0.25 and scaled along the arm about the shoulder pivot; slim arms are
    * a narrower box inside it.
    */
   public static double[][] armBox(double shoulderX, double shoulderY, double shoulderZ, double[] pose, boolean left,
                                   double headX, double headY, double headZ, double headYRot) {
      double grow = 0.25, x0 = (left ? -1 : -3) - grow, x1 = (left ? 3 : 1) + grow;
      double y0 = (-2 - grow) * pose[2], y1 = (10 + grow) * pose[2];
      double[] local = rotate(pose[0], pose[1], (x0 + x1) / 2, (y0 + y1) / 2, 0);
      double[][] box = new double[5][];
      box[0] = fromModel(new double[]{shoulderX + local[0], shoulderY + local[1], shoulderZ + local[2]},
         headX, headY, headZ, headYRot);
      for (int i = 0; i < 3; i++) {
         double[] m = rotate(pose[0], pose[1], i == 0 ? 1 : 0, i == 1 ? 1 : 0, i == 2 ? 1 : 0);
         double[] c = rotate(0.0, -headYRot, m[0], m[1], m[2]);
         // model to camera: y is down and z is backward in the model
         box[1 + i] = new double[]{c[0], -c[1], -c[2]};
      }
      box[4] = new double[]{(x1 - x0) / 2 / PX, (y1 - y0) / 2 / PX, (2 + grow) / PX};
      return box;
   }

   /**
    * Distance along {@code ray} (measured in the ray's length units) where it first meets {@code box} beyond the
    * camera's near plane, or {@link Double#MAX_VALUE} when it misses.
    */
   public static double hit(double[] origin, double[] ray, double[][] box) {
      double len = Math.sqrt(ray[0] * ray[0] + ray[1] * ray[1] + ray[2] * ray[2]);
      double lo = 0.05, hi = Double.MAX_VALUE;
      double rx = origin[0] - box[0][0], ry = origin[1] - box[0][1], rz = origin[2] - box[0][2];
      for (int i = 0; i < 3; i++) {
         double[] axis = box[1 + i];
         double e = rx * axis[0] + ry * axis[1] + rz * axis[2];
         double f = (ray[0] * axis[0] + ray[1] * axis[1] + ray[2] * axis[2]) / len;
         double half = box[4][i];
         if (Math.abs(f) < 1.0E-12) {
            if (Math.abs(e) > half) {
               return Double.MAX_VALUE;
            }
            continue;
         }
         double t1 = (-half - e) / f, t2 = (half - e) / f;
         lo = Math.max(lo, Math.min(t1, t2));
         hi = Math.min(hi, Math.max(t1, t2));
         if (lo > hi) {
            return Double.MAX_VALUE;
         }
      }
      return lo;
   }

   /** 5x5 points across the front of the head box (8 px, pitched about the neck), just inside its edges. */
   public static double[][] faceSamples(double[] centre, double pitch) {
      double pr = Math.toRadians(pitch), half = 4 / PX;
      double uy = Math.cos(pr), uz = Math.sin(pr), fy = -Math.sin(pr), fz = Math.cos(pr);
      double[][] out = new double[25][];
      for (int i = 0; i < 5; i++) {
         for (int j = 0; j < 5; j++) {
            double a = (-1 + (i + 0.5) / 2.5) * half * 0.9, b = (-1 + (j + 0.5) / 2.5) * half * 0.9;
            out[i * 5 + j] = new double[]{centre[0] + a, centre[1] + uy * b + fy * half, centre[2] + uz * b + fz * half};
         }
      }
      return out;
   }

   /** Model-space end of the hand for an arm pose from {@link #arm}. */
   public static double[] handEnd(double shoulderX, double shoulderY, double shoulderZ, double[] pose) {
      double[] v = rotate(pose[0], pose[1], 0.0, ARM_LENGTH * pose[2], 0.0);
      return new double[]{shoulderX + v[0], shoulderY + v[1], shoulderZ + v[2]};
   }

   private static double[] norm(double x, double y, double z) {
      double l = Math.sqrt(x * x + y * y + z * z);
      return new double[]{x / l, y / l, z / l};
   }

   private static double[] cross(double[] a, double[] b) {
      return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
   }
}
