import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "Spring Box — Маркетплейс",
  description: "Spring Box e-commerce platform",
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="uk">
      <body className="min-h-screen antialiased">{children}</body>
    </html>
  );
}
