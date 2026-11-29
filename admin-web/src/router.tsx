import { createBrowserRouter } from "react-router";
import { Layout } from "./Layout";
import { HomePage } from "./pages/HomePage";
import { LoginPage } from "./pages/LoginPage";

export const routes = [
  { path: "/login", element: <LoginPage /> },
  {
    path: "/",
    element: <Layout />,
    children: [{ index: true, element: <HomePage /> }],
  },
];

export const router = createBrowserRouter(routes);
