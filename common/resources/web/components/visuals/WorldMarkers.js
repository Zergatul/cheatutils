import * as http from '/http.js';
import { components } from '/components.js'
import { withCss } from '/components/Loader.js'

export function createComponent(template) {
    const args = {
        template: template,
        created() {
            this.resetMarker();
            http.get('/api/world-markers').then(response => {
                this.config = response;
            });
        },
        data() {
            return {
                config: null,
                marker: {}
            };
        },
        methods: {
            addMarker() {
                this.marker.enabled = true;
                this.config.entries.push(this.marker);
                http.post('/api/world-markers', this.config).then(response => {
                    this.resetMarker();
                    this.config = response;
                }, function (error) {
                    alert(error.response);
                });
            },
            fillCoords() {
                http.get('/api/coordinates').then(response => {
                    if (response) {
                        this.marker.x = response.x.toFixed(3);
                        this.marker.y = response.y.toFixed(3);
                        this.marker.z = response.z.toFixed(3);
                    }
                })
            },
            fillDimension() {
                http.get('/api/dimension').then(response => {
                    if (response) {
                        this.marker.dimension = response;
                    }
                });
            },
            remove(index) {
                this.config.entries.splice(index, 1);
                this.update();
            },
            resetMarker() {
                this.marker = {
                    x: 0,
                    y: 0,
                    z: 0,
                    minDistance: 0,
                    color: this.marker.color ?? -1, // color picker keeps showing last color
                    enabled: true
                };
            },
            update() {
                http.post('/api/world-markers', this.config).then(response => {
                    this.config = response;
                });
            }
        }
    };
    components.add(args, 'ColorBox');
    components.add(args, 'ColorPicker');
    components.add(args, 'SwitchCheckbox');
    components.add(args, 'FontPicker');
    return withCss(import.meta.url, args);
}