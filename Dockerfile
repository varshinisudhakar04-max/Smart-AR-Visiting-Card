FROM nginx:alpine

# Remove default nginx static content and copy the web app
RUN rm -rf /usr/share/nginx/html/*
COPY docs/ /usr/share/nginx/html/

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
