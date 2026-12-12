import flet as ft
from pathlib import Path
from functools import cache
import asyncio
import json
import os
import firebase
import dialogs

# Card colours by sensor status (status keys come from firebase.fetch_sensors_sync).
STATUS_COLORS = {
    "occupied": ft.Colors.RED_400,
    "free": ft.Colors.GREEN_400,
    "disconnected": ft.Colors.GREY_400,
}

def get_assets_dir() -> Path:
    default_assets_dir = Path(__file__).parent / "assets"
    return Path(os.environ.get("FLET_ASSETS_DIR", str(default_assets_dir))).resolve()

@cache
def load_locale(lang: str) -> dict[str, str]:
    path = get_assets_dir() / "locales" / f"{lang}.json"
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError):
        return {}

@cache
def load_vault() -> dict:
    path = get_assets_dir() / "vault.json"
    return json.loads(path.read_text(encoding="utf-8"))

async def main(page: ft.Page):
    device_info = await page.get_device_info()
    locales = device_info.locales if device_info else []
    lang = locales[0].language_code if locales else "en"

    default = load_locale("en")
    t = default if lang == "en" else {**default, **load_locale(lang)}

    def grid_extent(width: float | None) -> int:
        w = width or 0
        if w >= 1200:
            return 400
        if w >= 1000:
            return 240
        return 170

    classrooms_gridview = ft.GridView(
        max_extent=grid_extent(page.width),
        child_aspect_ratio=1.2,
    )

    error_shown = False

    def on_resize(_):
        classrooms_gridview.max_extent = grid_extent(page.width)
        page.update()

    async def load_sensors():
        nonlocal error_shown
        try:
            vault_data = load_vault()
            resume = await asyncio.to_thread(firebase.fetch_sensors_sync, vault_data)
            controls: list[ft.Control] = []
            for item in resume:
                card: list[ft.Control] = [
                    ft.Text(
                        f"{item['name']}: {t['status' + item['status'].capitalize()]}",
                        size=50,
                        text_align=ft.TextAlign.CENTER,
                    )
                ]
                user = dialogs.current_user["data"]
                if user:
                    card.append(
                        ft.IconButton(
                            ft.Icons.DELETE,
                            on_click=lambda e, i=item: dialogs.delete_device(page, i["id"], load_sensors),
                        )
                    )
                controls.append(
                    ft.Container(
                        alignment=ft.Alignment.CENTER,
                        bgcolor=STATUS_COLORS.get(item["status"], ft.Colors.PRIMARY_CONTAINER),
                        border_radius=8,
                        padding=12,
                        content=ft.Column(
                            card,
                            alignment=ft.MainAxisAlignment.CENTER,
                            horizontal_alignment=ft.CrossAxisAlignment.CENTER,
                        ),
                    )
                )
            classrooms_gridview.controls = controls
            error_shown = False
            page.update()
        except Exception as exc:
            print(f"error: {exc}")
            # The 60s refresh would otherwise stack one error row per minute.
            if not error_shown:
                page.add(ft.Text("Failed to establish connection"))
                error_shown = True
            page.update()

    page.adaptive = True
    page.on_resize = on_resize
    page.appbar = ft.AppBar(
        title=ft.Text(t["classroomStatusTitle"]),
        actions=[
            ft.IconButton(
                ft.Icons.ADMIN_PANEL_SETTINGS,
                on_click=lambda e: dialogs.show_admin_dialog(page, load_vault(), load_sensors, t),
            ),
            ft.IconButton(ft.Icons.INFO),
        ],
    )

    page.add(
        ft.SafeArea(
            expand=True,
            content=ft.Container(
                padding=10,
                content=classrooms_gridview,
                alignment=ft.Alignment.CENTER,
            ),
        )
    )

    async def refresh_loop():
        # Re-check ts every 60s so a silent sensor flips to disconnected.
        while True:
            await asyncio.sleep(60)
            await load_sensors()

    page.run_task(load_sensors)
    page.run_task(refresh_loop)

    loop = asyncio.get_running_loop()

    def on_db_change():
        asyncio.run_coroutine_threadsafe(load_sensors(), loop)

    firebase.watch_db(load_vault(), on_db_change)

if __name__ == "__main__":
    ft.run(main)
