import asyncio
import base64
import json

import flet as ft

import firebase

current_user = {"data": None}
email = ft.TextField(label="Email", width=300)
password = ft.TextField(label="Password", password=True, width=300)
error_text = ft.Text()


def _is_admin(user: dict) -> bool:
    try:
        payload = user["idToken"].split(".")[1]
        payload += "=" * (-len(payload) % 4)
        return bool(json.loads(base64.urlsafe_b64decode(payload)).get("admin"))
    except Exception:
        return False


async def do_login(e, page, vault, load_sensor, t):
    try:
        user = await asyncio.to_thread(firebase.login, vault, email.value, password.value)
        if not _is_admin(user):
            error_text.value = t["notAdmin"]
            error_text.update()
            return
        current_user["data"] = user
        error_text.value = t["loginSuccess"]
        error_text.update()
        await asyncio.sleep(1)
        page.appbar.actions = [
            ft.IconButton(ft.Icons.ADD, on_click=lambda e: show_add_device_dialog(page, load_sensor, t)),
            ft.IconButton(ft.Icons.LOGOUT, on_click=lambda e: logout(page, vault, load_sensor, t)),
        ]
        page.pop_dialog()
        page.update()
        await load_sensor()
    except Exception as exc:
        error_text.value = f"Error: {exc}"
        error_text.update()


async def logout(page, vault, load_sensor, t):
    current_user["data"] = None
    page.appbar.actions = [
        ft.IconButton(ft.Icons.ADMIN_PANEL_SETTINGS, on_click=lambda e: show_admin_dialog(page, vault, load_sensor, t)),
        ft.IconButton(ft.Icons.INFO),
    ]
    page.update()
    await load_sensor()


def show_admin_dialog(page, vault, load_sensor, t):
    email.label = t["emailLabel"]
    password.label = t["passwordLabel"]
    page.show_dialog(
        ft.AlertDialog(
            title=ft.Text(t["adminLoginTitle"]),
            content=ft.Column([email, password, error_text], tight=True),
            actions=[
                ft.TextButton(t["cancel"], on_click=lambda e: page.pop_dialog()),
                ft.TextButton(t["login"], on_click=lambda e: do_login(e, page, vault, load_sensor, t)),
            ],
        )
    )


def show_add_device_dialog(page, load_sensor, t):
    user = current_user["data"]
    if not user:
        return
    device_id_field = ft.TextField(label=t["deviceMacLabel"], hint_text="AA:BB:CC:DD:EE:FF", width=300)
    name_field = ft.TextField(label=t["deviceNameLabel"], width=300)
    local_error = ft.Text()

    async def do_add(e):
        try:
            await asyncio.to_thread(
                firebase.link_device,
                device_id_field.value.strip().upper(),
                user,
                name_field.value.strip(),
            )
            page.pop_dialog()
            await load_sensor()
        except Exception as exc:
            local_error.value = f"Error: {exc}"
            local_error.update()

    page.show_dialog(
        ft.AlertDialog(
            title=ft.Text(t["addDeviceTitle"]),
            content=ft.Column([device_id_field, name_field, local_error], tight=True),
            actions=[
                ft.TextButton(t["cancel"], on_click=lambda e: page.pop_dialog()),
                ft.TextButton(t["register"], on_click=do_add),
            ],
        )
    )


async def delete_device(page, device_id, load_sensor):
    user = current_user["data"]
    if not user:
        return
    try:
        await asyncio.to_thread(firebase.unlink_device, device_id, user)
        await load_sensor()
    except Exception as exc:
        page.show_dialog(ft.SnackBar(ft.Text(f"Error: {exc}")))
