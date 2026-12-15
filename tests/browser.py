"""Run with Vite and Spring running, test SMTP port 1025 available."""
from playwright.sync_api import sync_playwright
from mailbox_stub import mail
from uuid import uuid4
from pathlib import Path
import os

with sync_playwright() as pw:
    browser = pw.chromium.launch(channel=os.getenv("BROWSER_CHANNEL", "chrome"))
    page = browser.new_page(viewport={"width": 1440, "height": 950})
    page.set_default_timeout(10000)
    page.on("dialog", lambda dialog: dialog.accept())
    page.on("pageerror", lambda error: print(error))
    page.goto("http://localhost:5173")
    def click(label):
        page.get_by_role("button", name=label, exact=True).first.click()
    def submit(action, **fields):
        form=page.locator("form").filter(has=page.get_by_role("button",name=action,exact=True))
        for name,value in fields.items():
            el=form.locator(f'[name="{name}"]')
            if el.evaluate("el=>el.tagName")=="SELECT":
                el.select_option(index=value)
            else:
                el.fill(value)
        with page.expect_response(lambda res: res.url.lower().endswith("/"+action.lower())) as promise:
            form.locator("button").click()
        assert promise.value.ok, (action,promise.value.status)
    credentials=dict(email=str(uuid4())+"@finvault.test",password="Test8"+uuid4().hex)
    click("register")
    submit("register",name="Mira Shah",**credentials)
    submit("verify",code=mail.code,**credentials)
    submit("login",**credentials)
    submit("Open",label="Everyday",target=1)
    click("Accounts")
    submit("Open",label="Travel",target=2)
    page.get_by_text("Travel",exact=True).wait_for()
    submit("Deposit",account=1,amount="8500")
    page.get_by_text("₹8,500.00",exact=True).wait_for()
    recipient=page.locator("tbody tr").nth(1).locator("td").nth(2).inner_text()
    click("Payments")
    submit("Beneficiary",target=recipient,label="Holiday savings")
    submit("Transfer",account=1,target=recipient,amount="2500",label="Holiday savings")
    click("Overview")
    page.get_by_role("cell",name="Holiday savings").wait_for()
    Path("screenshots").mkdir(exist_ok=True)
    page.mouse.move(0,0)
    if page.locator(".toast").count(): page.locator(".toast").click()
    page.screenshot(path="screenshots/overview.png")
    page.set_viewport_size({"width":390,"height":844})
    assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
    click("Sign out")
    page.get_by_text("Welcome back").wait_for()
    browser.close()
    print("Browser flow passed")

