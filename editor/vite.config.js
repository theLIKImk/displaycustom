import {defineConfig} from 'vite';
import {realpathSync} from 'node:fs';
import {fileURLToPath} from 'node:url';

// Windows directory junctions may give cwd and imported modules different paths.
export default defineConfig({root:realpathSync(fileURLToPath(new URL('.',import.meta.url)))});
