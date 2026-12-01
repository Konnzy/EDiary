import { createRoot } from "react-dom/client";
import { createMemoryRouter, RouterProvider } from "react-router-dom";
import { afterEach, expect, test, vi } from "vitest";
import { page } from "vitest/browser";
import { adminAuthApi, registrationApi } from "@/lib/api.js";
import { setNavigationRouter } from "@/lib/navigation.js";
import { AdminLoginPage } from "@/pages/AdminLogin/AdminLoginPage.jsx";
import { RequestRegistrationForm } from "./RequestRegistrationForm.jsx";

let container;
let root;
let router;

function render(component) {
  container = document.createElement("div");
  document.body.append(container);
  root = createRoot(container);
  router = createMemoryRouter([{ path: "*", element: component }]);
  setNavigationRouter(router);
  root.render(<RouterProvider router={router} />);
}

afterEach(() => {
  root?.unmount();
  router?.dispose();
  setNavigationRouter(null);
  container?.remove();
  vi.restoreAllMocks();
});

test("requires a phone for teachers and parents, and sends no phone after switching to a student", async () => {
  vi.spyOn(registrationApi, "getOptions").mockResolvedValue({
    classes: [{ id: 5, label: "9-А" }],
    subjects: [{ id: 3, label: "Математика" }],
  });
  const submit = vi.spyOn(registrationApi, "submit").mockResolvedValue({});
  render(<RequestRegistrationForm />);

  const role = page.getByLabelText(/Роль/);
  const phone = page.getByLabelText(/Номер телефону/);
  await expect.element(phone).toBeVisible();
  await role.selectOptions("PARENT");
  await expect.element(phone).toBeVisible();
  await role.selectOptions("TEACHER");
  await page.getByRole("button", { name: "Подати заявку", exact: true }).click();
  await expect.element(phone).toHaveAttribute("aria-invalid", "true");
  await phone.fill("671234567");
  await role.selectOptions("STUDENT");
  await expect.element(phone).not.toBeInTheDocument();

  await page.getByLabelText(/^Ім’я/).fill("Олександр");
  await page.getByLabelText(/Прізвище/).fill("Коваленко");
  await page.getByLabelText(/Електронна пошта/).fill("student@example.test");
  await page.getByLabelText(/Дата народження/).fill(`12/05/${new Date().getFullYear() - 14}`);
  await page.getByLabelText(/^Клас/).selectOptions("5");
  await page.getByRole("checkbox").click();
  await page.getByRole("button", { name: "Подати заявку", exact: true }).click();

  await expect.poll(() => submit.mock.calls.length).toBe(1);
  const [payload] = submit.mock.calls[0];
  expect(payload).toMatchObject({ role: "STUDENT", requestedClassId: 5, termsAccepted: true });
  expect(payload).not.toHaveProperty("phone");
});

test("masks the admin code by default and submits it even when masked", async () => {
  const login = vi.spyOn(adminAuthApi, "login").mockResolvedValue({});
  render(<AdminLoginPage />);
  const code = page.getByLabelText("Службовий код доступу", { exact: true });
  await expect.element(code).toHaveAttribute("type", "password");
  await code.fill("abc123");
  await page.getByRole("button", { name: "Показати службовий код" }).click();
  await expect.element(code).toHaveAttribute("type", "text");
  await expect.element(code).toHaveValue("ABC-123");
  await page.getByRole("button", { name: "Приховати службовий код" }).click();
  await expect.element(code).toHaveAttribute("type", "password");

  await page.getByLabelText("Логін адміністратора").fill("admin.test");
  await page.getByLabelText("Пароль", { exact: true }).fill("ExamplePass!123");
  await page.getByRole("button", { name: "Увійти", exact: true }).click();
  await expect.poll(() => login.mock.calls.length).toBe(1);
  expect(login.mock.calls[0][0].accessCode).toBe("ABC-123");
});
