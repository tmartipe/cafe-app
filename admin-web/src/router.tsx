import { createBrowserRouter } from "react-router";
import { Layout } from "./Layout";
import { CajaPage } from "./pages/CajaPage";
import { HomePage } from "./pages/HomePage";
import { LoginPage } from "./pages/LoginPage";

export const routes = [
  { path: "/login", element: <LoginPage /> },
  {
    path: "/",
    element: <Layout />,
    children: [
      { index: true, element: <HomePage /> },
      { path: "caja", element: <CajaPage /> },
    ],
  },
];

export const router = createBrowserRouter(routes);
