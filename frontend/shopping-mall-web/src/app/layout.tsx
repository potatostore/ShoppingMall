import type { Metadata } from "next";
import { Bodoni_Moda, IBM_Plex_Sans_KR, Noto_Serif_KR } from "next/font/google";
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

// 결정 전까지 쓰는 한글 제목용 글꼴 (규칙집 3장 기본값)
const notoSerifKr = Noto_Serif_KR({
  variable: "--font-noto-serif-kr",
  weight: ["500", "700", "900"],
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
    <html lang="ko" className={`${ibmPlexSansKr.variable} ${notoSerifKr.variable} ${bodoniModa.variable}`}>
      <body className="min-h-screen bg-background text-foreground antialiased">
        <HeaderGate>
          <Header />
        </HeaderGate>
        {children}
      </body>
    </html>
  );
}
