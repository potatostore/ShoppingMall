'use client';

import { useEffect, useEffectEvent, useRef, useState } from "react";
import Button from "../components/ui/Button";

// 카카오(다음) 우편번호 서비스. 키 없이 스크립트만 불러오며, "우편번호 찾기"를 눌렀을 때만 내려받는다
const SCRIPT_URL = "https://t1.kakaocdn.net/mapjsapi/bundle/postcode/prod/postcode.v2.js";
const LOAD_TIMEOUT_MS = 8000;

type PostcodeData = {
    zonecode: string;
    address: string;
    roadAddress: string;
    jibunAddress: string;
    userSelectedType: "R" | "J";
    buildingName: string;
};

type PostcodeConstructor = new (options: {
    oncomplete: (data: PostcodeData) => void;
    width: string;
    height: string;
}) => { embed: (element: HTMLElement) => void };

declare global {
    interface Window {
        daum?: { Postcode?: PostcodeConstructor };
        kakao?: { Postcode?: PostcodeConstructor };
    }
}

const findPostcode = () => window.daum?.Postcode ?? window.kakao?.Postcode;

let loading: Promise<PostcodeConstructor> | null = null;

function loadPostcode(): Promise<PostcodeConstructor> {
    const loaded = findPostcode();
    if (loaded) return Promise.resolve(loaded);

    loading ??= new Promise<PostcodeConstructor>((resolve, reject) => {
        const script = document.createElement("script");
        const fail = () => {
            clearTimeout(timer);
            script.remove();
            loading = null; // 다음에 다시 시도할 수 있게
            reject(new Error("postcode script unavailable"));
        };
        const timer = setTimeout(fail, LOAD_TIMEOUT_MS);
        script.src = SCRIPT_URL;
        script.onload = () => {
            const Postcode = findPostcode();
            if (!Postcode) return fail();
            clearTimeout(timer);
            resolve(Postcode);
        };
        script.onerror = fail;
        document.head.appendChild(script);
    });
    return loading;
}

type PostcodeSearchProps = {
    onSelect: (result: { zipCode: string; address1: string }) => void;
    onFail: () => void;
    onClose: () => void;
};

export default function PostcodeSearch({ onSelect, onFail, onClose }: PostcodeSearchProps) {
    const containerRef = useRef<HTMLDivElement>(null);
    const [ready, setReady] = useState<boolean>(false);

    const complete = useEffectEvent((data: PostcodeData) => {
        const picked = data.userSelectedType === "J" ? data.jibunAddress : data.roadAddress;
        const building = data.userSelectedType === "R" && data.buildingName ? ` (${data.buildingName})` : "";
        onSelect({ zipCode: data.zonecode, address1: `${picked || data.address}${building}`.slice(0, 200) });
    });
    const fail = useEffectEvent(() => onFail());

    useEffect(() => {
        let cancelled = false;
        loadPostcode()
            .then((Postcode) => {
                const container = containerRef.current;
                if (cancelled || !container) return;
                container.replaceChildren();
                new Postcode({ width: "100%", height: "100%", oncomplete: (data) => complete(data) }).embed(container);
                setReady(true);
            })
            .catch(() => {
                if (!cancelled) fail();
            });
        return () => {
            cancelled = true;
        };
    }, []);

    return (
        <div className="border border-line">
            {/* embed 는 넣는 순간의 크기를 쓰므로 높이를 미리 잡아 둔다 */}
            <div className="relative">
                {!ready && (
                    <p role="status" className="absolute inset-x-0 top-0 px-3.5 py-3 text-sm text-ink-secondary">
                        우편번호 검색을 불러오는 중...
                    </p>
                )}
                <div ref={containerRef} className="h-[420px]" />
            </div>
            <Button variant="ghost" fullWidth onClick={onClose}>
                검색 닫기
            </Button>
        </div>
    );
}
