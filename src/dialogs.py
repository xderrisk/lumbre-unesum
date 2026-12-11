import flet as ft
import firebase
import asyncio

current_user = {"data": None}
email = ft.TextField(label="Email", width=300)
password = ft.TextField(label="Password", password=True, width=300)
error_text = ft.Text()

async def do_login(e, page, vault):
    try:
        user = await asyncio.to_thread(
            firebase.login, vault, email.value, password.value
        )
        current_user["data"] = user
        error_text.value = "Login successful"
        error_text.update()
        await asyncio.sleep(1)
        page.appbar.actions = [
            ft.IconButton(ft.Icons.LOGOUT, on_click=lambda e: logout(page, vault)),
        ]
        page.update()
        page.pop_dialog()
    except Exception as exc:
        error_text.value = f"Error: {exc}"
        error_text.update()

def logout(page, vault):
    current_user["data"] = None
    page.appbar.actions = [
        ft.IconButton(ft.Icons.ADMIN_PANEL_SETTINGS, on_click=lambda e: show_admin_dialog(page, vault)),
        ft.IconButton(ft.Icons.INFO),
    ]
    page.update()

def show_admin_dialog(page, vault):
    admi_sign_dialog = ft.AlertDialog(
        title=ft.Text("Admi Login"),
        content=ft.Column([email, password, error_text], tight=True),
        actions=[
            ft.TextButton("Cancel", on_click=lambda e: page.pop_dialog()),
            ft.TextButton("Login", on_click=lambda e: do_login(e, page, vault)),
        ],
    )
    page.show_dialog(admi_sign_dialog)
