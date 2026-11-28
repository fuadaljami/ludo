# Ludo Board Layouts & Index Mappings

This document specifies the exact logical indexing and spatial layout for both supported boards (`N = 4` and `N = 5`).

## 1. Parameterization

| Symbol | Formula | `N = 4` | `N = 5` |
|---|---|---|---|
| `arms` (`N`) | Board arms | `4` | `5` |
| `loop` (`L`) | `13 * N` | `52` (`0..51`) | `65` (`0..64`) |
| `mainLast` | `L - 1` | `51` | `64` |
| `homeFirst .. homeLast` | `L .. L + 4` | `52..56` | `65..69` |
| `finish` | `L + 5` | `57` | `70` |
| `start(arm)` | `13 * arm` | `0, 13, 26, 39` | `0, 13, 26, 39, 52` |
| `star(arm)` | `13 * arm + 8` | `8, 21, 34, 47` | `8, 21, 34, 47, 60` |

- **Safe squares:** `absIndex % 13 == 0 || absIndex % 13 == 8` (every arm's `start` and `star`, even on unoccupied arms).
- **Absolute loop mapping** for `1 <= steps <= mainLast`:
  ```
  absIndex = (start(seatArm) + steps - 1) mod L
  ```
- **Unvisited square:** A seat on `arm` never visits `(start(arm) - 1) mod L`. After `steps = mainLast` (which lands on `(start(arm) - 2) mod L`, directly at the mouth of its own home column), the token turns inward into `homeFirst .. homeLast`.

## 2. Seat-to-Arm Assignment

Formula: `arm_i = (2 * i * N + S) / (2 * S)` (exact integer division, rounding half up).

| `N` | `S` | Assigned Arms |
|---|---|---|
| `4` | `2` | `0, 2` |
| `4` | `3` | `0, 1, 3` |
| `4` | `4` | `0, 1, 2, 3` |
| `5` | `2` | `0, 3` |
| `5` | `3` | `0, 2, 3` |
| `5` | `4` | `0, 1, 3, 4` |
| `5` | `5` | `0, 1, 2, 3, 4` |

---

## 3. 4-Arm Board (`15 x 15` Grid)

Coordinates `(col, row)` use `col in 0..14` (left to right) and `row in 0..14` (top to bottom). Each cell center in unit-grid space is `(col + 0.5, row + 0.5)` inside a `15 x 15` board square.

Arm orientation (clockwise around the center `(6..8, 6..8)`):
- **Arm 0:** Bottom arm (`col 6..8, row 9..14`) — Yard in Bottom-Left `(0..5, 9..14)`
- **Arm 1:** Left arm (`col 0..5, row 6..8`) — Yard in Top-Left `(0..5, 0..5)`
- **Arm 2:** Top arm (`col 6..8, row 0..5`) — Yard in Top-Right `(9..14, 0..5)`
- **Arm 3:** Right arm (`col 9..14, row 6..8`) — Yard in Bottom-Right `(9..14, 9..14)`

### 3.1 Main Loop Mapping (`0..51`)

| Abs Index | `(col, row)` | Role | Abs Index | `(col, row)` | Role |
|---|---|---|---|---|---|
| `0` | `(6, 13)` | **Arm 0 Start** | `26` | `(8, 1)` | **Arm 2 Start** |
| `1` | `(6, 12)` | Loop | `27` | `(8, 2)` | Loop |
| `2` | `(6, 11)` | Loop | `28` | `(8, 3)` | Loop |
| `3` | `(6, 10)` | Loop | `29` | `(8, 4)` | Loop |
| `4` | `(6, 9)` | Loop | `30` | `(8, 5)` | Loop |
| `5` | `(5, 8)` | Loop | `31` | `(9, 6)` | Loop |
| `6` | `(4, 8)` | Loop | `32` | `(10, 6)` | Loop |
| `7` | `(3, 8)` | Loop | `33` | `(11, 6)` | Loop |
| `8` | `(2, 8)` | **Arm 0 Star** | `34` | `(12, 6)` | **Arm 2 Star** |
| `9` | `(1, 8)` | Loop | `35` | `(13, 6)` | Loop |
| `10` | `(0, 8)` | Loop | `36` | `(14, 6)` | Loop |
| `11` | `(0, 7)` | Arm 1 Home Mouth | `37` | `(14, 7)` | Arm 3 Home Mouth |
| `12` | `(0, 6)` | Corner (Arm 1 skips) | `38` | `(14, 8)` | Corner (Arm 3 skips) |
| `13` | `(1, 6)` | **Arm 1 Start** | `39` | `(13, 8)` | **Arm 3 Start** |
| `14` | `(2, 6)` | Loop | `40` | `(12, 8)` | Loop |
| `15` | `(3, 6)` | Loop | `41` | `(11, 8)` | Loop |
| `16` | `(4, 6)` | Loop | `42` | `(10, 8)` | Loop |
| `17` | `(5, 6)` | Loop | `43` | `(9, 8)` | Loop |
| `18` | `(6, 5)` | Loop | `44` | `(8, 9)` | Loop |
| `19` | `(6, 4)` | Loop | `45` | `(8, 10)` | Loop |
| `20` | `(6, 3)` | Loop | `46` | `(8, 11)` | Loop |
| `21` | `(6, 2)` | **Arm 1 Star** | `47` | `(8, 12)` | **Arm 3 Star** |
| `22` | `(6, 1)` | Loop | `48` | `(8, 13)` | Loop |
| `23` | `(6, 0)` | Loop | `49` | `(8, 14)` | Loop |
| `24` | `(7, 0)` | Arm 2 Home Mouth | `50` | `(7, 14)` | Arm 0 Home Mouth |
| `25` | `(8, 0)` | Corner (Arm 2 skips) | `51` | `(6, 14)` | Corner (Arm 0 skips) |

### 3.2 Home Columns (`steps 52..56`) & Center Finish (`57`)

| Arm | Step `52` | Step `53` | Step `54` | Step `55` | Step `56` | Finish Triangle Center (grid units) |
|---|---|---|---|---|---|---|
| `0` (Bottom) | `(7, 13)` | `(7, 12)` | `(7, 11)` | `(7, 10)` | `(7, 9)` | `(7.5, 8.33)` |
| `1` (Left) | `(1, 7)` | `(2, 7)` | `(3, 7)` | `(4, 7)` | `(5, 7)` | `(6.67, 7.5)` |
| `2` (Top) | `(7, 1)` | `(7, 2)` | `(7, 3)` | `(7, 4)` | `(7, 5)` | `(7.5, 6.67)` |
| `3` (Right) | `(13, 7)` | `(12, 7)` | `(11, 7)` | `(10, 7)` | `(9, 7)` | `(8.33, 7.5)` |

### 3.3 Yards (`steps = 0`)

Each yard is a `6 x 6` corner block with an inner `5.1 x 5.1` card (inset `0.45` cells). The upper `3.1` cells host the in-yard player HUD and die, while the 4 token slot centers sit in a neat horizontal row at `y0 + 4.48` inside the lower section so token taps and die taps never overlap:

| Arm | Yard Bounds `(cols, rows)` | Slot 0 | Slot 1 | Slot 2 | Slot 3 |
|---|---|---|---|---|---|
| `0` (Bottom-Left) | `(0..5, 9..14)` | `(1.25, 13.48)` | `(2.42, 13.48)` | `(3.58, 13.48)` | `(4.75, 13.48)` |
| `1` (Top-Left) | `(0..5, 0..5)` | `(1.25, 4.48)` | `(2.42, 4.48)` | `(3.58, 4.48)` | `(4.75, 4.48)` |
| `2` (Top-Right) | `(9..14, 0..5)` | `(10.25, 4.48)` | `(11.42, 4.48)` | `(12.58, 4.48)` | `(13.75, 4.48)` |
| `3` (Bottom-Right) | `(9..14, 9..14)` | `(10.25, 13.48)` | `(11.42, 13.48)` | `(12.58, 13.48)` | `(13.75, 13.48)` |

---

## 4. 5-Arm Board (`N = 5`, `L = 65`, `FINISH = 70`)

The 5-arm board generalizes the exact same arm geometry around a **central regular pentagon** of side length `3s` (where `s` is the cell width), preserving 5-fold rotational symmetry.

### 4.1 Unified Arm-Local Index Mapping (applies to `N = 4` and `N = 5`)

Every arm `a in 0 until N` has:
- Outward radial unit vector: `u_a = (cos(theta_a), sin(theta_a))` where `theta_a = pi/2 + a * (2 * pi / N)` (in screen coordinates with `+x` right, `+y` down; Arm `0` points straight down at `90 deg`, increasing clockwise: `90, 162, 234, 306, 18 deg`).
- Clockwise lateral unit vector: `t_a = (-sin(theta_a), cos(theta_a))`.
- Central polygon apothem (distance from board center `(0, 0)` to the inner edge of each arm):
  ```
  r_0 = 1.5 * s / tan(pi / N)
  ```
  (For `N = 4`, `r_0 = 1.5 * s`. For `N = 5`, `r_0 = 1.5 * s / tan(36 deg) ~= 2.06457 * s`.)
- Cell center on arm `a` at lateral lane `lane in {-1, 0, +1}` (along `t_a`) and radial row `d in 1..6` (from inner `1` to outer tip `6`):
  ```
  P(a, lane, d) = (r_0 + (d - 0.5) * s) * u_a + (lane * s) * t_a
  ```

Each contiguous 13-square block `13 * arm + localIndex` (`localIndex in 0..12`) maps identically on both `N = 4` and `N = 5`:

| `localIndex` | Arm | Lateral `lane` | Radial `d` | Role |
|---|---|---|---|---|
| `0` | `arm` | `+1` | `5` | **`start(arm)`** (`13 * arm`) |
| `1` | `arm` | `+1` | `4` | Loop (inward) |
| `2` | `arm` | `+1` | `3` | Loop (inward) |
| `3` | `arm` | `+1` | `2` | Loop (inward) |
| `4` | `arm` | `+1` | `1` | Loop (innermost) |
| `5` | `(arm + 1) % N` | `-1` | `1` | Loop (turns onto next arm) |
| `6` | `(arm + 1) % N` | `-1` | `2` | Loop (outward) |
| `7` | `(arm + 1) % N` | `-1` | `3` | Loop (outward) |
| `8` | `(arm + 1) % N` | `-1` | `4` | **`star(arm)`** (`13 * arm + 8`) |
| `9` | `(arm + 1) % N` | `-1` | `5` | Loop (outward) |
| `10` | `(arm + 1) % N` | `-1` | `6` | Loop (outermost) |
| `11` | `(arm + 1) % N` | `0` | `6` | Home mouth of `(arm + 1) % N` |
| `12` | `(arm + 1) % N` | `+1` | `6` | Outer corner before `start((arm + 1) % N)` |

### 4.2 5-Arm Loop Index Table (`0..64`)

| Arm `a` | `start(a)` (`d=5, +1`) | Inward `d=4..1, +1` | Turn onto Arm `(a+1)%5` (`d=1..3, -1`) | `star(a)` (`d=4, -1`) | Outward `d=5..6, -1` | Next Home Mouth (`d=6, 0`) | Next Outer Corner (`d=6, +1`) |
|---|---|---|---|---|---|---|---|
| `0` | `0` | `1, 2, 3, 4` | `5, 6, 7` | `8` | `9, 10` | `11` (Arm 1) | `12` (Arm 1) |
| `1` | `13` | `14, 15, 16, 17` | `18, 19, 20` | `21` | `22, 23` | `24` (Arm 2) | `25` (Arm 2) |
| `2` | `26` | `27, 28, 29, 30` | `31, 32, 33` | `34` | `35, 36` | `37` (Arm 3) | `38` (Arm 3) |
| `3` | `39` | `40, 41, 42, 43` | `44, 45, 46` | `47` | `48, 49` | `50` (Arm 4) | `51` (Arm 4) |
| `4` | `52` | `53, 54, 55, 56` | `57, 58, 59` | `60` | `61, 62` | `63` (Arm 0) | `64` (Arm 0) |

Example from Spec Section 12 (Scenario 20): Arm 4 token at `steps = 14` is at `abs = (52 + 14 - 1) mod 65 = 0` (`start(0)`, Arm 0's start square).

### 4.3 5-Arm Home Columns, Finish Center & Yards

- **Home columns (`steps 65..69`)** for Arm `a`: `P(a, lane = 0, d)` for `d = 5, 4, 3, 2, 1` (`steps = 65..69` respectively).
- **Center Finish (`steps = 70`):** Five congruent isosceles triangles partitioning the central regular pentagon (vertices at `P_corner(a)` between adjacent arms, apex at `(0, 0)`). Arm `a`'s triangle centroid lies at `(2/3) * r_0 * u_a`.
- **Yards (`steps = 0`):** Each Arm `a`'s yard sits in the wedge clockwise between Arm `a` and Arm `(a + 1) % 5` at bisector angle `theta_a + pi / 5` and radial center `r_yard = r_0 + 3.8 * s`, with 4 token slots arranged in a local `2 x 2` square rotated to align with the bisector.
- **Outer bounding radius:** `R_max = hypot(r_0 + 6 * s, 1.5 * s)`. On a canvas of side `D = min(width, height)` with margin `m`, choose `s = (D / 2 - m) / R_max` (on `N = 5`, `r_0 + 6s ~= 8.065s`, `R_max ~= 8.203s`, giving cells of ~`21.9 dp` on a `360 dp` phone).
