import { expect, test, type Page } from "@playwright/test";

const SAMPLE_PRODUCT_ID = "11111111-1111-1111-1111-111111111111";
const SAMPLE_ORDER_ID = "22222222-2222-2222-2222-222222222222";
const SAMPLE_CATEGORY_ID = "33333333-3333-3333-3333-333333333333";
const SAMPLE_SEGMENT_ID = "44444444-4444-4444-4444-444444444444";

async function mockApi(page: Page, role: "BUYER" | "SELLER" | "ADMIN" = "ADMIN") {
  await page.route("**/api/v1/**", async (route) => {
    const url = new URL(route.request().url());
    const path = url.pathname;
    const method = route.request().method();

    if (path.endsWith("/users/me")) {
      return route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          id: "00000000-0000-0000-0000-000000000001",
          email: "test@springbox.dev",
          fullName: "Test User",
          role,
          createdAt: "2026-12-01T00:00:00Z",
        }),
      });
    }

    if (path.endsWith("/catalog/segments")) {
      return route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify([
          {
            id: SAMPLE_SEGMENT_ID,
            name: "Електроніка",
            slug: "electronics",
            sortOrder: 1,
            categories: [
              {
                id: SAMPLE_CATEGORY_ID,
                segmentId: SAMPLE_SEGMENT_ID,
                name: "Ноутбуки",
                slug: "laptops",
                sortOrder: 1,
              },
            ],
          },
        ]),
      });
    }

    if (path.endsWith("/catalog/products") && method === "GET") {
      return route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          items: [
            {
              id: SAMPLE_PRODUCT_ID,
              sellerSub: "seller-1",
              categoryId: SAMPLE_CATEGORY_ID,
              title: "Spring Box Ultrabook",
              slug: "spring-box-ultrabook",
              description: "Тестовий ноутбук для E2E перевірки",
              price: 39999,
              currency: "UAH",
              stockQuantity: 10,
              attributes: { RAM: "16GB" },
              status: "ACTIVE",
              media: [],
              createdAt: "2026-12-01T00:00:00Z",
            },
          ],
          nextCursor: null,
          hasNext: false,
        }),
      });
    }

    if (path.endsWith(`/catalog/products/${SAMPLE_PRODUCT_ID}`)) {
      return route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          id: SAMPLE_PRODUCT_ID,
          sellerSub: "seller-1",
          categoryId: SAMPLE_CATEGORY_ID,
          title: "Spring Box Ultrabook",
          slug: "spring-box-ultrabook",
          description: "Тестовий ноутбук для E2E перевірки",
          price: 39999,
          currency: "UAH",
          stockQuantity: 10,
          attributes: { RAM: "16GB" },
          status: "ACTIVE",
          media: [],
          createdAt: "2026-12-01T00:00:00Z",
        }),
      });
    }

    if (path.includes("/interactions/")) {
      if (path.endsWith("/stats")) {
        return route.fulfill({
          status: 200,
          contentType: "application/json",
          body: JSON.stringify({
            productId: SAMPLE_PRODUCT_ID,
            views: 42,
            likes: 7,
            likedByMe: false,
            reviewsCount: 0,
            averageRating: 0,
          }),
        });
      }
      if (path.endsWith("/reviews")) {
        return route.fulfill({
          status: 200,
          contentType: "application/json",
          body: JSON.stringify([]),
        });
      }
      return route.fulfill({ status: 202, body: "" });
    }

    if (path.endsWith("/cart")) {
      return route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          items: [
            {
              productId: SAMPLE_PRODUCT_ID,
              title: "Spring Box Ultrabook",
              price: 39999,
              currency: "UAH",
              quantity: 1,
              lineTotal: 39999,
              stockQuantity: 10,
              imageUrl: null,
              sellerSub: "seller-1",
            },
          ],
          totalAmount: 39999,
          totalItems: 1,
          currency: "UAH",
        }),
      });
    }

    if (path.endsWith("/orders/my") || path.endsWith("/seller/orders")) {
      return route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify([
          {
            id: SAMPLE_ORDER_ID,
            buyerSub: "00000000-0000-0000-0000-000000000001",
            status: "PENDING_PAYMENT",
            totalAmount: 39999,
            currency: "UAH",
            shippingAddress: "Київ, вул. Хрещатик 1",
            recipientName: "Іван Франко",
            recipientPhone: "+380991112233",
            paymentMethod: "ONLINE_TEST",
            idempotencyKey: "e2e-key",
            items: [
              {
                id: "55555555-5555-5555-5555-555555555555",
                productId: SAMPLE_PRODUCT_ID,
                sellerSub: "seller-1",
                titleSnapshot: "Spring Box Ultrabook",
                priceSnapshot: 39999,
                quantity: 1,
                lineTotal: 39999,
              },
            ],
            createdAt: "2026-12-01T00:00:00Z",
            updatedAt: "2026-12-01T00:00:00Z",
          },
        ]),
      });
    }

    if (path.endsWith(`/orders/${SAMPLE_ORDER_ID}`)) {
      return route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          id: SAMPLE_ORDER_ID,
          buyerSub: "00000000-0000-0000-0000-000000000001",
          status: "PENDING_PAYMENT",
          totalAmount: 39999,
          currency: "UAH",
          shippingAddress: "Київ, вул. Хрещатик 1",
          recipientName: "Іван Франко",
          recipientPhone: "+380991112233",
          paymentMethod: "ONLINE_TEST",
          idempotencyKey: "e2e-key",
          items: [],
          createdAt: "2026-12-01T00:00:00Z",
          updatedAt: "2026-12-01T00:00:00Z",
        }),
      });
    }

    if (path.endsWith(`/payments/order/${SAMPLE_ORDER_ID}`)) {
      return route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          id: "66666666-6666-6666-6666-666666666666",
          orderId: SAMPLE_ORDER_ID,
          buyerSub: "00000000-0000-0000-0000-000000000001",
          amount: 39999,
          currency: "UAH",
          status: "PENDING",
          idempotencyKey: "e2e-pay-key",
          createdAt: "2026-12-01T00:00:00Z",
          updatedAt: "2026-12-01T00:00:00Z",
        }),
      });
    }

    if (path.endsWith("/seller/products")) {
      return route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify([]),
      });
    }

    if (path.endsWith("/admin/users")) {
      return route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({ content: [], totalElements: 0, totalPages: 0 }),
      });
    }

    if (path.endsWith("/admin/catalog/categories")) {
      return route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify([]),
      });
    }

    return route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify({}),
    });
  });
}

const ALL_PAGES: Array<{ name: string; path: string; expectedText?: RegExp }> = [
  { name: "Home catalog", path: "/", expectedText: /Spring Box/i },
  { name: "Product detail", path: `/products/${SAMPLE_PRODUCT_ID}`, expectedText: /Spring Box Ultrabook/i },
  { name: "Cart", path: "/cart", expectedText: /Spring Box Ultrabook/i },
  { name: "Checkout", path: "/checkout", expectedText: /Оформлення/i },
  { name: "Orders", path: "/orders", expectedText: /Замовлення|39/i },
  { name: "Payment", path: `/payments/${SAMPLE_ORDER_ID}`, expectedText: /Оплата|39/i },
  { name: "Login", path: "/login", expectedText: /Вхід|Увійти/i },
  { name: "Register", path: "/register", expectedText: /Реєстрація/i },
  { name: "Confirm email", path: "/confirm", expectedText: /Підтвердження/i },
  { name: "Forgot password", path: "/forgot-password", expectedText: /Відновлення|парол/i },
  { name: "Profile", path: "/profile", expectedText: /Профіль|Test User/i },
  { name: "Seller dashboard", path: "/seller", expectedText: /Продавц|Товари/i },
  { name: "Admin dashboard", path: "/admin", expectedText: /Адмін|Категорії|Користувачі/i },
];

test.describe("All 13 Spring Box pages E2E", () => {
  for (const route of ALL_PAGES) {
    test(`renders ${route.name} (${route.path}) without runtime errors`, async ({ page }) => {
      const pageErrors: string[] = [];
      page.on("pageerror", (err) => pageErrors.push(err.message));

      await mockApi(page, "ADMIN");
      const response = await page.goto(route.path, { waitUntil: "domcontentloaded" });

      expect(response?.status()).toBeLessThan(500);
      await expect(page.locator("body")).not.toBeEmpty();
      if (route.expectedText) {
        await expect(page.locator("body")).toContainText(route.expectedText);
      }
      expect(pageErrors).toEqual([]);
    });
  }
});
