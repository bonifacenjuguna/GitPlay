import type { Metadata, Viewport } from "next";
import { SITE_URL } from "@/lib/config";
import "./globals.css";

const description =
  "GitPlay is an independent, native Android client for GitHub. Browse your repositories, files and READMEs from your phone.";

export const metadata: Metadata = {
  metadataBase: new URL(SITE_URL),
  title: { default: "GitPlay — Git, made easier on mobile", template: "%s · GitPlay" },
  description,
  openGraph: { title: "GitPlay", description, type: "website", siteName: "GitPlay" },
};

export const viewport: Viewport = {
  themeColor: [
    { media: "(prefers-color-scheme: dark)", color: "#000000" },
    { media: "(prefers-color-scheme: light)", color: "#f5f7ff" },
  ],
};

// Dark is the default; a saved "light" preference is applied before first paint.
const themeScript = `try{if(localStorage.getItem("theme")==="light")document.documentElement.classList.remove("dark")}catch(e){}`;

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en" className="dark" suppressHydrationWarning>
      <head>
        <script dangerouslySetInnerHTML={{ __html: themeScript }} />
      </head>
      <body className="min-h-dvh antialiased">
        {children}
      </body>
    </html>
  );
}
