import type { NextConfig } from 'next';

const nextConfig: NextConfig = {
  transpilePackages: ['@cso/game-core', '@cso/i18n'],
  output: 'standalone'
};

export default nextConfig;
