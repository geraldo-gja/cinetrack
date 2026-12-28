const target = process.env.API_ORIGIN || 'http://127.0.0.1:8080';

module.exports = {
  '/api/v1/**': { target, changeOrigin: true },
  '/demo/posters/**': { target, changeOrigin: true },
};
