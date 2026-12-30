/* eslint-disable @next/next/no-img-element */
import { createHash } from "node:crypto";
import { readFileSync } from "node:fs";
import path from "node:path";

const APK = "/downloads/AnimeMars.apk";

function apkInfo() {
  const data = readFileSync(path.join(process.cwd(), "public", "downloads", "AnimeMars.apk"));
  return {
    size: (data.length / 1024 / 1024).toFixed(1),
    sha256: createHash("sha256").update(data).digest("hex"),
  };
}

const steps = [
  "Откройте эту страницу на Android-телефоне и нажмите «Скачать APK».",
  "Откройте скачанный файл. Если Android спросит, разрешите установку из этого браузера.",
  "Play Защита может предупредить о неизвестном разработчике — это ожидаемо для личной сборки.",
  "Зарегистрируйтесь в приложении (аккаунт хранится на телефоне).",
  "Для Студийной Банды, AniDUB и субтитров впишите свой токен Kodik: Настройки → Источники → Сохранить.",
];

const shots = [
  { src: "/shots/home.png", alt: "Главная с новинками" },
  { src: "/shots/details.png", alt: "Карточка тайтла с выбором озвучки" },
  { src: "/shots/customize.png", alt: "Экран оформления" },
];

export default function Home() {
  const apk = apkInfo();
  return (
    <main className="min-h-screen bg-gradient-to-b from-[#120c0c] to-[#3a150e] px-5 py-12 text-[#f7ece8]">
      <div className="mx-auto max-w-3xl space-y-10">
        <header className="space-y-4 text-center">
          <h1 className="text-4xl font-bold">AnimeMars</h1>
          <p className="text-[#b5a19b]">Аниме с русской озвучкой. Приложение для Android 8.0 и новее.</p>
          <a
            href={APK}
            download="AnimeMars.apk"
            className="inline-block rounded-2xl bg-[#e2532f] px-8 py-4 text-lg font-semibold text-white hover:bg-[#c9441f]"
          >
            Скачать APK · {apk.size} МБ
          </a>
          <p className="break-all text-xs text-[#8a7670]">SHA-256: {apk.sha256}</p>
        </header>

        <section className="rounded-2xl bg-white/5 p-6">
          <h2 className="mb-3 text-xl font-semibold">Установка</h2>
          <ol className="list-decimal space-y-2 pl-5 text-sm">
            {steps.map((step) => (
              <li key={step}>{step}</li>
            ))}
          </ol>
        </section>

        <section className="grid grid-cols-3 gap-3">
          {shots.map((shot) => (
            <img key={shot.src} src={shot.src} alt={shot.alt} className="rounded-xl border border-white/10" />
          ))}
        </section>
      </div>
    </main>
  );
}
