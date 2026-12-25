import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "Bhawsar Shadi Admin",
  description: "Secure moderation console for Bhawsar Shadi",
};

export default function RootLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="en">
      <body>{children}</body>
    </html>
  );
}
