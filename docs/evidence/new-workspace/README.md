# Independent Workspace Preview Evidence

## Current Login Viewport Check (2026-11-28)

ego-browser 2.2.1 opened the current integrated login page at `http://127.0.0.1:5175/` and captured 1440x900, 1280x800, and 768x1024. Each viewport showed the identifier input, password input, and submit button; `document.documentElement.scrollWidth` matched the viewport width at every size. Captures: `current-login-1440x900.png`, `current-login-1280x800.png`, and `current-login-768x1024.png`. The username/password inputs had visible labels but no `name` attributes in the DOM snapshot. No credentials were entered; authenticated role pages, keyboard workflows, and API behavior were not covered. This is a login-layout check, not full QA-22 acceptance.

Round scripts: `round-01-current-login-multiview.mjs` and `round-02-close-browser-task.mjs`.

The workspace is now the default authenticated frontend entry. On 2026-11-25, ego-browser 2.2.1 opened `http://127.0.0.1:5173/` at 1440x900 and confirmed the default login view renders its identifier, password, and submit controls. Screenshot: `replacement-login-1440x900.png`. No credentials were entered, so this capture does not verify authenticated API data or workflows.

Captured with ego-browser 2.2.1 on 2026-11-24 from `http://127.0.0.1:5174/new-workspace-preview.html`.

The screenshots document layout only. The browser used a localStorage role display marker without an auth token. No API fixture, authenticated API request, or write operation was used. Empty-state visuals are therefore not evidence of real backend data rendering.

| View | Evidence |
|---|---|
| ADMIN overview, 1440x900 | `admin-shell-1440x900.png` |
| ADMIN overview, 1280x800 | `admin-shell-1280x800.png` |
| ADMIN overview, 1920x1080 | `admin-shell-1920x1080.png` |
| TEACHER navigation, 1440x900 | `teacher-shell-1440x900.png` |
| COUNSELOR navigation, 1440x900 | `counselor-shell-1440x900.png` |
| STUDENT navigation, 1440x900 | `student-shell-1440x900.png` |

ego-browser confirmed the role-specific navigation labels and ADMIN student-list empty state. At 1280x800, 1440x900 and 1920x1080, `document.documentElement.scrollWidth` equaled `clientWidth`. Tab focus reached the brand link. The authenticated workflows, populated data, loading/error states and operation outcomes were not reviewed.

After visual feedback on 2026-11-24, the full topbar was removed. The page-title row has a right-side avatar; clicking it opens a rounded logout menu. The transparent sidebar shows the signed-in user's name as the profile link, separated from the lower edge by a light divider. Current-user role labels are removed from the overview/profile. The main white surface reaches the viewport bottom with square lower corners; radii are 16px outer, 14px inner panels, 12px controls/menu and 8px menu item. Enabled primary buttons use blue with white text; disabled primary buttons use light blue. Active navigation uses bold text and a subtle neutral mask only. ego-browser confirmed no topbar node, avatar/logout menu behavior, bottom-filling white surface, name/profile state, button colors and no horizontal overflow at 1280x800, 1440x900, and 1920x1080. The profile screen was inspected at 1440x900. Updated profile capture: `profile-shell-1440x900.png`.

For the teaching-data workflow, the create-entry controls now form a horizontal scrolling row above the department directory. Each labeled button opens its corresponding second-level form dialog; the trailing ellipsis opens the same choices as an icon-only overflow menu with an accessible label and tooltip. ego-browser verified the action row, directory order, department dialog, overflow menu and dropdown radius at 1440x900. An error raised by the remote student picker appears in a fixed top-right toast and disappeared after 3.2 seconds; screenshots: `foundation-actions-1440x900.png` and `foundation-dialog-1440x900.png`.

Follow-up verification on 2026-11-24 checked the course dialog, the overflow menu and the shared dark-green/white dropdown treatment. ego-browser computed styles confirmed the logout and overflow menus use the same dark-green surface, white text, and 12px radius; the select popup's `No data` message also computes to white on the matching dark surface. The remote student picker produced two overlapping error notices; both used the fixed toast stack and cleared after the 3-second timers. Screenshot: `toast-stack-1440x900.png`.

On 2026-11-25, ego-browser rechecked the default integrated frontend. The teaching-data action strip is above the department directory, the actions wrap in a horizontal scrolling container, each action opens its corresponding modal, and the icon-only overflow offers the same actions. The student picker failure generated two fixed-position error toasts that staggered and cleared after 3.2 seconds. `npm run build` passed with the production entry/workspace chunks below 300 kB each (CSS 381.23 kB). Authenticated backend records and write submissions were not exercised in this browser run.
