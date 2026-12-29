import Link from "next/link";
import { cookies } from "next/headers";
import { SITE } from "@/lib/site";
import MobileNav from "./MobileNav";

// 방향 A: 테두리 없는 상단 한 줄. 왼쪽 제호 + 오른쪽 `=` 메뉴 버튼 하나 (규칙집 6장 7·8번)
export default async function Header() {
    const cookieStore = await cookies();
    const isLoggedIn = cookieStore.has("accessToken");

    return (
        <header className="sticky top-0 z-30 bg-background">
            <nav className="mx-auto flex h-16 max-w-6xl items-center justify-between pl-5 pr-2 sm:pl-8 sm:pr-5">
                <Link href="/" className="inline-flex min-h-11 items-center font-display text-[22px] font-normal leading-[1.15] text-ink">
                    {SITE.name}
                </Link>
                <MobileNav isLoggedIn={isLoggedIn} />
            </nav>
        </header>
    );
}
