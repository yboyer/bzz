import { createReleaseConfig } from '@yboyer/semantic-release-config'

export default createReleaseConfig({
  npm: false,
  gitAssets: false,
  prepareCmd: 'bash .github/scripts/build-release.sh ${nextRelease.version}',
  github: {
    assets: ['build/Bzz-*.apk'],
  },
})
