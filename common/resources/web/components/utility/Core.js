import * as http from '/http.js'
import { components } from '/components.js'
import { withCss } from '/components/Loader.js'

// Accepts URLs too, and returns the name in the same form as browsers send it.
function parseHostName(value) {
    try {
        const host = new URL(value.includes('://') ? value : 'http://' + value).hostname;
        // Chromium encodes invalid characters instead of throwing an error.
        return host.includes('%') ? null : host;
    } catch {
        return null;
    }
}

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
            hostNames: {
                get() {
                    return this.server.allowedHosts.join('\n');
                },
                set(value) {
                    this.server.allowedHosts = value.split('\n');
                }
            },
            hostsChanged() {
                return this.server.listenMode !== 'LOCALHOST' &&
                    this.hostNames.trim() !== this.config.allowedHosts.join('\n');
            },
            bindingChanged() {
                return this.server.port !== this.config.port ||
                    this.server.listenMode !== this.config.listenMode ||
                    this.server.listenIp !== this.config.listenIp;
            },
            changed() {
                return this.bindingChanged || this.hostsChanged;
            }
        },
        methods: {
            async updateScripting() {
                this.config = await http.post('/api/core', this.config);
            },
            async applyServer() {
                // A live allowlist update keeps the actual port, which can differ from the configured port.
                let redirect = this.bindingChanged;
                let allowedHosts = this.config.allowedHosts;
                if (this.hostsChanged) {
                    const hosts = new Set();
                    for (const line of this.server.allowedHosts) {
                        const name = line.trim();
                        if (!name) {
                            continue;
                        }
                        const host = parseHostName(name);
                        if (!host) {
                            alert('Invalid host name: ' + name + '. Enter one name per line, for example my-pc.');
                            return;
                        }
                        hosts.add(host);
                    }
                    allowedHosts = [...hosts];

                    const host = location.hostname;
                    const alwaysAllowed = host === 'localhost' || host.startsWith('[') || /^\d+\.\d+\.\d+\.\d+$/.test(host);
                    const keepHost = !redirect || this.server.listenMode === 'ALL';
                    if (keepHost && !alwaysAllowed && !hosts.has(host)) {
                        if (!confirm('Remove ' + host + '? You will need to reopen CheatUtils using the IP address of the computer running Minecraft.')) {
                            return;
                        }
                        redirect = false;
                    }
                }
                try {
                    this.config = await http.post('/api/core', {
                        ...this.server,
                        allowedHosts,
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

                if (!redirect) {
                    return;
                }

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