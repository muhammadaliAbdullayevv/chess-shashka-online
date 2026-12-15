import type { Metadata } from 'next';
import './globals.css';

export const metadata: Metadata = {
  title: 'Chess & Shashka Online — Grandmaster Edition',
  description: 'Play online Chess and Uzbekistan Shashka against players, friends, and bots on Web and Android.'
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="uz">
      <body className="antialiased">{children}</body>
    </html>
  );
}
