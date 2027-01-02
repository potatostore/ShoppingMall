import type { Metadata } from "next";
import { Bodoni_Moda, Diphylleia, IBM_Plex_Sans_KR } from "next/font/google";
import "./globals.css";
import Header from "./components/Header";
import HeaderGate from "./components/HeaderGate";
import { SITE } from "@/lib/site";

const ibmPlexSansKr = IBM_Plex_Sans_KR({
  variable: "--font-ibm-plex-kr",
  weight: ["400", "500", "600", "700"],
  preload: false,
});

const bodoniModa = Bodoni_Moda({
  variable: "--font-bodoni-moda",
  subsets: ["latin"],
  weight: ["400", "500", "600", "700"],
  style: ["normal", "italic"],
});

// 디자인 방향 A 제목용 한글 글꼴 (규칙집 3장: 400 단일 굵기, 20px 이상 전용)
const diphylleia = Diphylleia({
  variable: "--font-diphylleia",
  weight: "400",
  preload: false,
});

export const metadata: Metadata = {
  title: SITE.name,
  description: SITE.description,
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    // 글꼴 변수는 <html> 에 둔다. --font-sans 는 :root 에서 계산되므로 <body> 에 두면 값이 무효가 된다
    <html lang="ko" className={`${ibmPlexSansKr.variable} ${diphylleia.variable} ${bodoniModa.variable}`}>
      <body className="min-h-screen bg-background text-foreground antialiased">
        <HeaderGate>
          <Header />
        </HeaderGate>
        {children}
      </body>
    </html>
  );
}
