'use client';

import { usePathname } from "next/navigation";
import type { ReactNode } from "react";

// 매거진(/)은 화면 전체를 쓰고, 로그인(/login)은 상단 사진 위에 자기 메뉴 버튼을 두므로 공통 헤더를 숨긴다
const HIDDEN_PATHS = ["/", "/login"];

export default function HeaderGate({ children }: { children: ReactNode }) {
    return HIDDEN_PATHS.includes(usePathname()) ? null : children;
}
