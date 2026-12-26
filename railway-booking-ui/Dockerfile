FROM node:24-alpine AS build
WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci

COPY . .

ARG API_GATEWAY_URL=""
ARG RAZORPAY_KEY_ID=""
ARG ENABLE_DEMO_PAYMENTS="false"
ENV API_GATEWAY_URL=${API_GATEWAY_URL}
ENV RAZORPAY_KEY_ID=${RAZORPAY_KEY_ID}
ENV ENABLE_DEMO_PAYMENTS=${ENABLE_DEMO_PAYMENTS}

RUN npm run build:prod

FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/railway-booking-ui/browser /usr/share/nginx/html
EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
