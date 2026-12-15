import * as http from '/http.js'
import { components } from '/components.js'
import { withCss } from '/components/Loader.js'

export function createComponent(template) {
    const args = {
        template: template,
        created() {
            http.get('/api/core').then(response => {
                this.config = response;
                this.server = { ...response };
            });
        },
        data() {
            return {
                config: null,
                server: null
            };
        },
        computed: {
            changed() {
                return this.server.port !== this.config.port ||
                    this.server.listenMode !== this.config.listenMode ||
                    this.server.listenIp !== this.config.listenIp;
            }
        },
        methods: {
            async updateScripting() {
                this.config = await http.post('/api/core', this.config);
            },
            async applyServer() {
                try {
                    this.config = await http.post('/api/core', {
                        ...this.server,
                        advancedScripting: this.config.advancedScripting
                    });
                } catch (error) {
                    const message = error.code === 400
                        ? 'Enter an IP address assigned to the computer running Minecraft.'
                        : 'Could not save server settings.';
                    alert(message);
                    return;
                }
                this.server = { ...this.config };

                const url = new URL(location.href);
                if (this.config.listenMode === 'LOCALHOST') {
                    url.hostname = 'localhost';
                } else if (this.config.listenMode === 'SPECIFIC') {
                    const ip = this.config.listenIp;
                    url.hostname = ip.includes(':') ? '[' + ip + ']' : ip;
                }
                url.port = this.config.port;
                if (url.origin !== location.origin) {
                    setTimeout(() => location.assign(url.href), 1500);
                }
            }
        }
    };
    components.add(args, 'SwitchCheckbox');
    components.add(args, 'Radio');
    components.add(args, 'Description');
    return withCss(import.meta.url, args);
}